/*
 * 测试数据：
 * - V4 种子商家 user_id=2 拥有门店 1、2、3，不拥有门店 999。
 * - 新注册商家手机号 "13800002991" 的首店为 Integration Kitchen。
 * - 新商家第二家门店为 Integration East Branch / Shanghai / 200 Integration Road /
 *   021-55502991 / 08:00-20:00 / Chinese / Second location。
 * - 使用 Spring Boot 完整上下文与真实 MySQL 8.4（执行当前全部 Flyway 迁移）；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - 种子商家查询到的门店集合恰好是 1、2、3，不包含其他商家门店。
 * - 新商家新增门店后同时存在 store 与 merchant_store 记录，并可在其门店列表中按创建顺序读到。
 * - 新门店不会出现在种子商家的门店列表中。
 * - 测试事务结束时回滚，不污染种子数据库；共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 在全新 MySQL 8.4 库执行当前全部迁移。
 * 2. 调用 MerchantStoreService 查询种子商家门店并核对集合。
 * 3. 注册新商家、创建第二家门店，再查询数据库和两商家门店列表。
 */
package com.quickbite.modules.store.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.session.SessionUser;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * 验证商家多门店查询和新增在真实 MySQL 8.4 上的归属隔离与事务写入。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")
class MerchantStoreIntegrationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private MerchantStoreService merchantStoreService;

    @Autowired
    private JdbcClient jdbcClient;

    /** 种子商家只能读取 merchant_store 授权的三家门店。 */
    @Test
    void seedMerchantListsOnlyOwnedStores() {
        List<MerchantStoreView> stores = merchantStoreService.listStores(2L);

        Set<Long> storeIds = stores.stream().map(MerchantStoreView::storeId).collect(Collectors.toSet());
        assertEquals(Set.of(1L, 2L, 3L), storeIds);
        assertFalse(storeIds.contains(999L));
    }

    /** 新商家新增门店必须同时写入 store 与 merchant_store，并与其他商家隔离。 */
    @Test
    void newMerchantCreatesSecondStoreOwnedBySameAccount() {
        SessionUser merchant = authService
                .registerMerchant(
                        null,
                        "secret1234",
                        "Chain Owner",
                        "13800002991",
                        "Integration Kitchen",
                        "Shanghai",
                        "100 Integration Road",
                        "021-55502990",
                        "09:00-21:00",
                        null,
                        null)
                .sessionUser();

        MerchantStoreView created = merchantStoreService.createStore(
                merchant.userId(),
                new MerchantStoreCreateRequest(
                        "Integration East Branch",
                        "Shanghai",
                        "200 Integration Road",
                        "021-55502991",
                        "08:00-20:00",
                        "Chinese",
                        "Second location"));

        assertTrue(created.storeId() > 0);
        assertEquals("Integration East Branch", created.name());
        assertEquals("Second location", created.description());

        List<MerchantStoreView> ownStores = merchantStoreService.listStores(merchant.userId());
        assertEquals(
                List.of("Integration Kitchen", "Integration East Branch"),
                ownStores.stream().map(MerchantStoreView::name).toList());

        assertEquals(
                1,
                jdbcClient
                        .sql(
                                """
                                SELECT COUNT(*)
                                  FROM merchant_store
                                 WHERE user_id = :userId
                                   AND store_id = :storeId
                                """)
                        .param("userId", merchant.userId())
                        .param("storeId", created.storeId())
                        .query(Integer.class)
                        .single());

        Set<Long> seedStoreIds = merchantStoreService.listStores(2L).stream()
                .map(MerchantStoreView::storeId)
                .collect(Collectors.toSet());
        assertFalse(seedStoreIds.contains(created.storeId()));
    }
}
