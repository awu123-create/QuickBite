/*
 * 测试数据：
 * - 菜品 12 归属门店 3，is_available=false，门店 is_open=true。
 * - 菜品 3 归属门店 1，is_available=true，门店 is_open=false。
 * - 当前顾客 ID 为 1。
 *
 * 期望结果：
 * - 不可售菜品与打烊门店均在写 cart_item 前返回 409/40900。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造 CartRepository 替身并注入 CartService。
 * 2. 分别模拟不可售菜品和打烊门店，断言冲突且未执行 upsert。
 * 3. 纯单元测试，不启动 Spring 上下文，不连接 MySQL。
 */
package com.quickbite.modules.cart.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.quickbite.platform.api.ApiException;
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

    private void verifyNoMoreCartWrites() {
        verify(cartRepository, never()).upsertItem(anyLong(), anyLong(), anyInt());
    }
}
