/*
 * 测试数据：
 * - 菜品 12 归属门店 3，is_available=false，门店 is_open=true。
 * - 菜品 3 归属门店 1，is_available=true，门店 is_open=false。
 * - 门店 1 存在且营业中；门店 99 不存在。
 * - 当前顾客 ID 为 1。
 *
 * 期望结果：
 * - 不可售菜品与打烊门店均在写 cart_item 前返回 409/40900。
 * - 清空购物车只删除当前门店条目并返回空购物车；门店不存在返回 404/40400。
 * - 共运行 4 个测试，期望 4 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造 CartRepository 替身并注入 CartService。
 * 2. 分别模拟不可售菜品、打烊门店、清空购物车和门店不存在，断言结果与仓储调用。
 * 3. 纯单元测试，不启动 Spring 上下文，不连接 MySQL。
 */
package com.quickbite.modules.cart.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * 验证加入购物车前对菜品可售和门店营业状态的冲突校验。
 */
@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private CartRepository cartRepository;

    private CartService cartService;

    /** 初始化使用替身仓储的购物车服务。 */
    @BeforeEach
    void setUp() {
        cartService = new CartService(cartRepository);
    }

    /** 不可售菜品不得加入或用新数量覆盖购物车。 */
    @Test
    void rejectsUnavailableMenuItemBeforeUpsert() {
        when(cartRepository.findMenuItem(12L))
                .thenReturn(Optional.of(new CartRepository.MenuItemState(12L, 3L, false, true)));

        ApiException exception = assertThrows(ApiException.class, () -> cartService.setItemQuantity(1L, 12L, 1));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verifyNoMoreCartWrites();
    }

    /** 打烊门店不得新增或修改购物车数量。 */
    @Test
    void rejectsClosedStoreBeforeUpsert() {
        when(cartRepository.findMenuItem(3L))
                .thenReturn(Optional.of(new CartRepository.MenuItemState(3L, 1L, true, false)));

        ApiException exception = assertThrows(ApiException.class, () -> cartService.setItemQuantity(1L, 3L, 1));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        verifyNoMoreCartWrites();
    }

    /** 清空购物车必须只删除当前门店条目并返回空购物车。 */
    @Test
    void clearCartRemovesStoreScopedItemsAndReturnsEmptyView() {
        when(cartRepository.findStore(1L))
                .thenReturn(Optional.of(new CartRepository.StoreState("QuickBite Central", true)));

        CartView cleared = cartService.clearCart(1L, 1L);

        assertEquals(1L, cleared.storeId());
        assertEquals("QuickBite Central", cleared.storeName());
        assertTrue(cleared.storeOpen());
        assertTrue(cleared.items().isEmpty());
        assertEquals(0, BigDecimal.ZERO.compareTo(cleared.subtotal()));
        assertEquals(0, cleared.totalQuantity());
        verify(cartRepository).clearStoreItems(1L, 1L);
    }

    /** 清空不存在的门店必须在写仓储前返回 404。 */
    @Test
    void clearCartRejectsMissingStore() {
        when(cartRepository.findStore(99L)).thenReturn(Optional.empty());

        ApiException exception = assertThrows(ApiException.class, () -> cartService.clearCart(1L, 99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        assertEquals(40400, exception.code());
        verify(cartRepository, never()).clearStoreItems(anyLong(), anyLong());
    }

    private void verifyNoMoreCartWrites() {
        verify(cartRepository, never()).upsertItem(anyLong(), anyLong(), anyInt());
    }
}
