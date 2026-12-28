/*
 * 测试数据：
 * - 当前顾客 1 清空门店 1 购物车后返回空购物车（storeName=QuickBite Central Kitchen，storeOpen=true）。
 * - AuthService 与 CartService 使用 Mockito 替身。
 * - 未登录场景由认证服务抛出 401/40100 AuthException。
 *
 * 期望结果：
 * - DELETE /api/cart?storeId=1 返回 200 空购物车信封并调用 clearCart(1, 1)。
 * - 缺少 storeId 返回 400/40000；未登录返回 401/40100，且不访问购物车服务。
 * - 共运行 3 个测试，期望 3 个通过。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载 CartController 与 Spring MVC。
 * 2. 模拟会话用户、清空购物车结果与认证异常。
 * 3. 使用 MockMvc 断言状态码、字段与统一错误信封。
 */
package com.quickbite.modules.cart.internal;

import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证清空当前门店购物车接口的会话鉴权与统一错误信封。
 */
@WebMvcTest(CartController.class)
class CartControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private CartService cartService;

    /** 已登录顾客清空购物车必须返回 200 空购物车信封。 */
    @Test
    void clearsCartForCurrentCustomerAndStore() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(cartService.clearCart(1L, 1L))
                .thenReturn(new CartView(1L, "QuickBite Central Kitchen", true, List.of(), new BigDecimal("0.00"), 0));

        mockMvc.perform(delete("/api/cart").param("storeId", "1").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.storeId").value(1))
                .andExpect(jsonPath("$.data.storeName").value("QuickBite Central Kitchen"))
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.subtotal").value(0.0))
                .andExpect(jsonPath("$.data.totalQuantity").value(0));

        verify(cartService).clearCart(1L, 1L);
    }

    /** 缺少 storeId 必须返回 400 错误信封且不访问购物车服务。 */
    @Test
    void rejectsMissingStoreId() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);

        mockMvc.perform(delete("/api/cart").session(session))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(40000));

        verifyNoInteractions(cartService);
    }

    /** 未登录清空购物车必须返回 401 错误信封。 */
    @Test
    void mapsAuthenticationFailureTo401Envelope() throws Exception {
        when(authService.requireCustomerId(nullable(HttpSession.class)))
                .thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(delete("/api/cart").param("storeId", "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Login is required."));

        verifyNoInteractions(cartService);
    }
}
