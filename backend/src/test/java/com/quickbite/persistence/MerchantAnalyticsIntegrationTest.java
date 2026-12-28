/*
 * 测试数据：
 * - V4 英文种子：门店 1 已付款订单 8 笔、营收 510.00（排除 1013 未付款与 1014 已取消）；门店 2 营收 210.00。
 * - 新注册商家使用唯一手机号 13900009999、email=null，自动创建一家无订单、无菜单的新门店。
 *
 * 期望结果：
 * - 门店 1 的 14 条查询返回：8 单/510.00/63.75、菜名 Black Pepper Beef Rice 售出 6 份营收 228.00、
 *   滞销菜仅菜品 13、集合运算人数 4/3/1、差集仅用户 7、全满贯用户集合 {1,5,6,7}。
 * - 门店 2 滞销菜列表为空、营收 210.00；门店 3 差集为空、全满贯用户为 {7}。
 * - 新空门店汇总为 0、客单价与平均配送分钟数为 null、全部列表为空；跨门店授权被真实拒绝。
 * - 测试结束事务回滚，共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 启动完整 Spring Boot 上下文，由 Flyway 在临时容器 MySQL 8.4 上执行全部 Flyway 迁移（含 V6 索引与 V7 角色表）。
 * 2. 调用 MerchantAnalyticsService 查询门店 1/2/3 的快照并断言九类查询外部可观测结果。
 * 3. 通过 AuthService 注册新商家创建空门店，断言空态指标与 requireMerchantStore 跨店拒绝。
 */
package com.quickbite.persistence;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.analytics.internal.MerchantAnalyticsService;
import com.quickbite.modules.analytics.internal.MerchantAnalyticsSnapshotView;
import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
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
 * 在真实 MySQL 8.4 容器上验证看板九类 SQL 结果、空态与门店隔离。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")
class MerchantAnalyticsIntegrationTest {

    @Autowired
    private MerchantAnalyticsService analyticsService;

    @Autowired
    private AuthService authService;

    @Autowired
    private JdbcClient jdbcClient;

    /** 种子门店的九类查询必须严格排除未付与取消订单并返回预期边界结果。 */
    @Test
    void computesExpectedSeedMetricsAcrossStores() {
        MerchantAnalyticsSnapshotView store1 = analyticsService.getDashboard(1L);
        assertEquals(8L, store1.sales().paidOrderCount());
        assertMoney("510.00", store1.sales().revenue());
        assertMoney("63.75", store1.sales().averageOrderValue());

        assertEquals(
                Set.of(1L, 5L, 6L, 7L),
                store1.customerSales().stream()
                        .map(MerchantAnalyticsSnapshotView.CustomerSalesRow::userId)
                        .collect(Collectors.toSet()));
        assertEquals(8, store1.fulfillmentOrders().size());
        assertTrue(store1.fulfillmentOrders().stream()
                .allMatch(row -> "QuickBite Central Kitchen".equals(row.storeName())));
        assertTrue(
                store1.fulfillmentOrders().stream().noneMatch(row -> row.orderId() == 1013L || row.orderId() == 1014L));

        MerchantAnalyticsSnapshotView.ItemRevenueRow topItem =
                store1.itemRevenue().get(0);
        assertEquals("Black Pepper Beef Rice", topItem.itemName());
        assertEquals(6L, topItem.unitsSold());
        assertMoney("228.00", topItem.revenue());

        assertEquals(
                List.of(13L),
                store1.unsoldItems().stream()
                        .map(MerchantAnalyticsSnapshotView.UnsoldItemRow::itemId)
                        .toList());
        assertEquals(3, store1.categoryHierarchy().size());
        assertEquals(3, store1.aboveStoreAverageItems().size());
        assertEquals(2, store1.categoryPremiumItems().size());

        assertEquals(30, store1.trend().days().size());
        assertEquals(store1.asOfDate(), store1.trend().days().get(29).date());
        assertEquals(
                store1.asOfDate().minusDays(29), store1.trend().days().get(0).date());
        long trendOrders = store1.trend().days().stream()
                .mapToLong(MerchantAnalyticsSnapshotView.DailyTrendPoint::orderCount)
                .sum();
        assertTrue(trendOrders >= 6L, "近 30 天趋势至少覆盖种子非边界订单");
        assertTrue(store1.trend().completedDeliveryCount() >= 5L);
        assertNotNull(store1.trend().averageDeliveryMinutes());

        assertEquals(4, store1.audiences().orderedOrReviewed().size());
        assertEquals(3, store1.audiences().orderedAndReviewed().size());
        assertEquals(
                List.of(7L),
                store1.audiences().orderedNotReviewed().stream()
                        .map(MerchantAnalyticsSnapshotView.CustomerIdentityRow::userId)
                        .toList());
        assertEquals(Set.of(1L, 5L, 6L, 7L), userIds(store1.fullCoverageCustomers()));

        MerchantAnalyticsSnapshotView store2 = analyticsService.getDashboard(2L);
        assertEquals(4L, store2.sales().paidOrderCount());
        assertMoney("210.00", store2.sales().revenue());
        assertTrue(store2.unsoldItems().isEmpty());
        assertEquals(2, store2.audiences().orderedNotReviewed().size());
        assertEquals(Set.of(1L, 5L), userIds(store2.fullCoverageCustomers()));

        MerchantAnalyticsSnapshotView store3 = analyticsService.getDashboard(3L);
        assertEquals(2, store3.unsoldItems().size());
        assertTrue(store3.audiences().orderedNotReviewed().isEmpty());
        assertEquals(Set.of(7L), userIds(store3.fullCoverageCustomers()));
    }

    /** 新注册商家的空门店必须返回干净空态，且数据库授权拒绝跨店访问。 */
    @Test
    void handlesEmptyStoreAndEnforcesStoreAuthorization() {
        AuthService.RegistrationResult registration = authService.registerMerchant(
                null,
                "demo1234",
                "Analytics Owner",
                "13900009999",
                "Analytics Empty Store",
                "Shanghai",
                "100 Test Road",
                "021-55509999",
                "10:00-20:00",
                "Chinese",
                null);
        long newStoreId = jdbcClient
                .sql("SELECT store_id FROM merchant_store WHERE user_id = :userId")
                .param("userId", registration.sessionUser().userId())
                .query(Long.class)
                .single();

        assertDoesNotThrow(() -> authService.requireMerchantStore(2L, 1L));
        ApiException crossStore = assertThrows(
                ApiException.class,
                () -> authService.requireMerchantStore(
                        registration.sessionUser().userId(), 1L));
        assertEquals(403, crossStore.status().value());
        ApiException reverseCrossStore =
                assertThrows(ApiException.class, () -> authService.requireMerchantStore(2L, newStoreId));
        assertEquals(403, reverseCrossStore.status().value());

        MerchantAnalyticsSnapshotView empty = analyticsService.getDashboard(newStoreId);
        assertEquals(0L, empty.sales().paidOrderCount());
        assertMoney("0", empty.sales().revenue());
        assertNull(empty.sales().averageOrderValue());
        assertTrue(empty.customerSales().isEmpty());
        assertTrue(empty.unsoldItems().isEmpty());
        assertTrue(empty.categoryHierarchy().isEmpty());
        assertTrue(empty.itemRevenue().isEmpty());
        assertEquals(30, empty.trend().days().size());
        assertEquals(
                0L,
                empty.trend().days().stream()
                        .mapToLong(MerchantAnalyticsSnapshotView.DailyTrendPoint::orderCount)
                        .sum());
        assertEquals(0L, empty.trend().completedDeliveryCount());
        assertNull(empty.trend().averageDeliveryMinutes());
        assertTrue(empty.aboveStoreAverageItems().isEmpty());
        assertTrue(empty.categoryPremiumItems().isEmpty());
        assertTrue(empty.audiences().orderedOrReviewed().isEmpty());
        assertTrue(empty.audiences().orderedAndReviewed().isEmpty());
        assertTrue(empty.audiences().orderedNotReviewed().isEmpty());
        assertTrue(empty.fulfillmentOrders().isEmpty());
        assertTrue(empty.fullCoverageCustomers().isEmpty());
    }

    private static Set<Long> userIds(List<MerchantAnalyticsSnapshotView.CustomerIdentityRow> rows) {
        return rows.stream()
                .map(MerchantAnalyticsSnapshotView.CustomerIdentityRow::userId)
                .collect(Collectors.toSet());
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }
}
