/*
 * 测试数据：
 * - 当前顾客 1 的订单 1010 状态 READY、总额 50.00、菜品总件数 2、门店 QuickBite Central Kitchen。
 * - 结算预览门店 1 营业中，购物车 76.00 共 3 件，默认地址 1。
 * - 新锁单请求使用门店 1、地址 1、备注 "No cilantro"；返回订单 2000（PENDING_PAYMENT）。
 * - AuthService 与 CustomerOrderService 使用 Mockito 替身。
 * - 未登录场景由认证服务抛出 401/40100 AuthException。
 *
 * 期望结果：
 * - GET /api/orders 使用 Session 顾客 ID 并返回 200 与订单列表信封。
 * - GET /api/orders/checkout-preview?storeId=1 返回 200 结算预览；缺少 storeId 返回 400 信封。
 * - POST /api/orders 返回 201，POST /api/orders/2000/cancel 返回 200 与 CANCELLED。
 * - 未登录返回 401/40100 JSON 错误信封，且不访问订单服务。
 * - 共运行 6 个测试，期望 6 个通过。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载 OrderController 与 Spring MVC。
 * 2. 模拟会话用户、订单列表、结算预览与认证异常。
 * 3. 使用 MockMvc 断言 HTTP 状态、字段与统一信封。
 */
package com.quickbite.modules.order.internal;

import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.modules.order.OrderStatus;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证当前顾客订单列表路由、会话鉴权和统一错误信封。
 */
@WebMvcTest(OrderController.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private CustomerOrderService customerOrderService;

    /** 已登录顾客必须获得自己的订单列表。 */
    @Test
    void listsOrdersForCurrentCustomer() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(customerOrderService.listOrders(1L)).thenReturn(List.of(orderSummary()));

        mockMvc.perform(get("/api/orders").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].orderId").value(1010))
                .andExpect(jsonPath("$.data[0].storeName").value("QuickBite Central Kitchen"))
                .andExpect(jsonPath("$.data[0].status").value("READY"))
                .andExpect(jsonPath("$.data[0].itemCount").value(2));
    }

    /** 已登录顾客必须获得指定门店的结算页只读预览。 */
    @Test
    void returnsCheckoutPreviewForCurrentCustomer() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(customerOrderService.getCheckoutPreview(1L, 1L)).thenReturn(checkoutPreview());

        mockMvc.perform(get("/api/orders/checkout-preview")
                        .param("storeId", "1")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.storeId").value(1))
                .andExpect(jsonPath("$.data.storeName").value("QuickBite Central Kitchen"))
                .andExpect(jsonPath("$.data.storeOpen").value(true))
                .andExpect(jsonPath("$.data.totalQuantity").value(3))
                .andExpect(jsonPath("$.data.totalAmount").value(76.0))
                .andExpect(jsonPath("$.data.hasUnavailableItems").value(false))
                .andExpect(jsonPath("$.data.items[0].name").value("Herb Chicken Rice"))
                .andExpect(jsonPath("$.data.addresses[0].addressId").value(1))
                .andExpect(jsonPath("$.data.defaultAddressId").value(1));
    }

    /** 缺少 storeId 必须返回 400 错误信封。 */
    @Test
    void mapsMissingPreviewStoreIdTo400Envelope() throws Exception {
        mockMvc.perform(get("/api/orders/checkout-preview"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(40000));

        verifyNoInteractions(authService, customerOrderService);
    }

    /** 未登录访问订单列表必须返回 401 错误信封。 */
    @Test
    void mapsAuthenticationFailureTo401Envelope() throws Exception {
        when(authService.requireCustomerId(nullable(HttpSession.class)))
                .thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Login is required."));

        verifyNoInteractions(customerOrderService);
    }

    /** 锁单请求必须绑定请求体并返回 201 待付款订单。 */
    @Test
    void createsPendingPaymentOrderFromJsonRequest() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(customerOrderService.createOrder(1L, new CreateOrderRequest(1L, 1L, "No cilantro")))
                .thenReturn(detail(OrderStatus.PENDING_PAYMENT));

        mockMvc.perform(
                        post("/api/orders")
                                .session(session)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {"storeId":1,"addressId":1,"remark":"No cilantro"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderId").value(2000))
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.items[0].itemName").value("Herb Chicken Rice"));
    }

    /** 取消未付订单必须返回统一信封中的已取消详情。 */
    @Test
    void cancelsOrderForCurrentCustomer() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(customerOrderService.cancelOrder(1L, 2000L)).thenReturn(detail(OrderStatus.CANCELLED));

        mockMvc.perform(post("/api/orders/2000/cancel").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderId").value(2000))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    private static CheckoutPreviewView checkoutPreview() {
        Instant now = Instant.parse("2026-12-27T05:00:00Z");
        return new CheckoutPreviewView(
                1L,
                "QuickBite Central Kitchen",
                true,
                "Shanghai",
                "18 People Road",
                "10:00-22:00",
                List.of(
                        new CheckoutPreviewView.CheckoutItem(
                                1L,
                                7L,
                                "Herb Chicken Rice",
                                "Roasted chicken and rice.",
                                new BigDecimal("32.00"),
                                null,
                                2,
                                new BigDecimal("64.00"),
                                true),
                        new CheckoutPreviewView.CheckoutItem(
                                3L,
                                2L,
                                "Jasmine Iced Tea",
                                null,
                                new BigDecimal("12.00"),
                                null,
                                1,
                                new BigDecimal("12.00"),
                                true)),
                3,
                new BigDecimal("76.00"),
                false,
                List.of(new CheckoutPreviewView.CheckoutAddress(
                        1L,
                        "Home",
                        "Alex Morgan",
                        "13800001001",
                        "Shanghai",
                        "88 West Nanjing Road, Apt 602",
                        true,
                        now,
                        now)),
                1L);
    }

    private static CustomerOrderDetailView detail(OrderStatus status) {
        Instant now = Instant.parse("2026-12-27T05:00:00Z");
        return new CustomerOrderDetailView(
                2000L,
                1L,
                "QuickBite Central Kitchen",
                status,
                "Alex Morgan",
                "13800001001",
                "88 West Nanjing Road, Apt 602, Shanghai",
                "No cilantro",
                new BigDecimal("76.00"),
                null,
                null,
                now,
                now,
                List.of(new CustomerOrderItemView(41L, 1L, "Herb Chicken Rice", new BigDecimal("32.00"), 2)));
    }

    private static CustomerOrderSummaryView orderSummary() {
        Instant now = Instant.parse("2026-12-27T05:00:00Z");
        return new CustomerOrderSummaryView(
                1010L,
                1L,
                "QuickBite Central Kitchen",
                OrderStatus.READY,
                new BigDecimal("50.00"),
                2L,
                "88 West Nanjing Road, Apt 602, Shanghai",
                now.minusSeconds(60),
                now.minusSeconds(120),
                now);
    }
}
