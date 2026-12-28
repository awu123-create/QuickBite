/*
 * 测试数据：
 * - 商家账号 2 拥有门店 1、2；新增门店输入包含首尾空白，菜系为空字符串。
 * - 非法输入缺少门店城市。
 *
 * 期望结果：
 * - 查询直接返回仓储中按授权顺序排列的门店。
 * - 新增门店会裁剪文本、将空菜系写为 null，并附带当前商家账号 ID。
 * - 缺少必填城市时在访问仓储前返回 400/40000。
 * - 共运行 3 个测试，期望 3 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造 StoreRepository 替身并注入服务。
 * 2. 调用查询、创建和非法创建，断言返回值、仓储参数与错误码。
 * 3. 纯单元测试，不启动 Spring 上下文或连接数据库。
 */
package com.quickbite.modules.store.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.platform.api.ApiException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * 验证商家多门店查询、创建参数规范化与必填字段校验。
 */
@ExtendWith(MockitoExtension.class)
class MerchantStoreServiceTest {

    @Mock
    private StoreRepository storeRepository;

    private MerchantStoreService merchantStoreService;

    /** 初始化使用替身仓储的门店服务。 */
    @BeforeEach
    void setUp() {
        merchantStoreService = new MerchantStoreService(storeRepository);
    }

    /** 查询当前商家的门店必须返回仓储中的稳定顺序。 */
    @Test
    void listsStoresOwnedByMerchant() {
        List<MerchantStoreView> stores = List.of(store(1L, "First"), store(2L, "Second"));
        when(storeRepository.listByMerchant(2L)).thenReturn(stores);

        assertEquals(stores, merchantStoreService.listStores(2L));
        verify(storeRepository).listByMerchant(2L);
    }

    /** 新增门店必须规范化输入并写入门店与商家授权关系。 */
    @Test
    void createsNormalizedStoreForCurrentMerchant() {
        when(storeRepository.createWithMerchantOwner(
                        2L, "East Branch", "Shanghai", "100 East Road", "021-55501000", "09:00-21:00", null, null))
                .thenReturn(9L);
        MerchantStoreView created = store(9L, "East Branch");
        when(storeRepository.findByMerchant(2L, 9L)).thenReturn(Optional.of(created));

        MerchantStoreView result = merchantStoreService.createStore(
                2L,
                new MerchantStoreCreateRequest(
                        " East Branch ", " Shanghai ", " 100 East Road ", " 021-55501000 ", " 09:00-21:00 ", " ", " "));

        assertEquals(created, result);
        ArgumentCaptor<String> cuisineTypeCaptor = ArgumentCaptor.forClass(String.class);
        verify(storeRepository)
                .createWithMerchantOwner(
                        eq(2L),
                        eq("East Branch"),
                        eq("Shanghai"),
                        eq("100 East Road"),
                        eq("021-55501000"),
                        eq("09:00-21:00"),
                        cuisineTypeCaptor.capture(),
                        isNull());
        assertNull(cuisineTypeCaptor.getValue());
    }

    /** 缺少必填字段必须在访问仓储前返回 400。 */
    @Test
    void rejectsMissingStoreFieldBeforeWriting() {
        ApiException exception = assertThrows(
                ApiException.class,
                () -> merchantStoreService.createStore(
                        2L,
                        new MerchantStoreCreateRequest(
                                "East Branch", " ", "100 East Road", "021-55501000", "09:00-21:00", null, null)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(storeRepository);
    }

    private static MerchantStoreView store(long storeId, String name) {
        return new MerchantStoreView(
                storeId, name, null, null, null, "Shanghai", "100 East Road", "021-55501000", "09:00-21:00", true);
    }
}
