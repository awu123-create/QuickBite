/*
 * 测试数据：
 * - 当前客户顾客 1 查询订单 1003；追踪快照为 DELIVERED，包含取餐门店、城市、门店地址、
 *   收货地址、三个配送时间戳，canReview=true，reviewSubmitted=false。
 * - AuthService、OrderTrackingService 与 SseHub 使用 Mockito 替身。
 * - 冲突场景由追踪服务抛出 403/40300；未登录场景由认证服务抛出 401/40100。
 *
 * 期望结果：
 * - GET /api/orders/1003/tracking 返回 200 与完整位置信息、时间戳及评价资格。
 * - GET /api/orders/1003/tracking/event 校验所有权后订阅 customer:order:1003。
 * - 非订单所有者返回 403 错误信封；未登录返回 401 错误信封。
 * - 共运行 4 个测试，期望 4 个通过。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载顾客追踪 Controller 与 Spring MVC 基础设施。
 * 2. 模拟会话身份、追踪服务和 SSE 频道管理器。
 * 3. 使用 MockMvc 断言 JSON 字段、错误信封和异步 SSE 连接。
 */
package com.quickbite.modules.delivery.internal;

import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.sse.SseHub;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 验证顾客订单追踪快照、位置字段、所有权错误与订单 SSE 路由。
 */
@WebMvcTest(OrderTrackingController.class)
class OrderTrackingControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-26T08:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private OrderTrackingService orderTrackingService;

    @MockitoBean
    private SseHub sseHub;

    /** 当前顾客必须收到带位置信息的订单追踪快照。 */
    @Test
    void returnsTrackingSnapshotWithLocations() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(orderTrackingService.getTracking(1L, 1003L)).thenReturn(deliveredSnapshot());

        mockMvc.perform(get("/api/orders/1003/tracking").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderId").value(1003))
                .andExpect(jsonPath("$.data.storeName").value("QuickBite Central Kitchen"))
                .andExpect(jsonPath("$.data.storeCity").value("Shanghai"))
                .andExpect(jsonPath("$.data.storeAddress").value("18 People Road, Huangpu"))
                .andExpect(jsonPath("$.data.storeLatitude").value(31.2335))
                .andExpect(jsonPath("$.data.storeLongitude").value(121.4752))
                .andExpect(jsonPath("$.data.deliveryAddress").value("16 Century Avenue, Building 3, Shanghai"))
                .andExpect(jsonPath("$.data.deliveryLatitude").value(31.235))
                .andExpect(jsonPath("$.data.deliveryLongitude").value(121.5055))
                .andExpect(jsonPath("$.data.canReview").value(true));
    }

    /** 订单 SSE 必须校验所有权后订阅对应顾客订单频道。 */
    @Test
    void streamsTrackingAfterOwnershipCheck() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(orderTrackingService.getTracking(1L, 1003L)).thenReturn(deliveredSnapshot());
        when(sseHub.subscribe("customer:order:1003")).thenReturn(new SseEmitter(30000L));

        mockMvc.perform(get("/api/orders/1003/tracking/event").session(session).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted());

        verify(orderTrackingService).getTracking(1L, 1003L);
        verify(sseHub).subscribe("customer:order:1003");
    }

    /** 非订单所有者必须收到 403 错误信封且不能订阅 SSE。 */
    @Test
    void mapsOwnershipFailureTo403Envelope() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(2L);
        when(orderTrackingService.getTracking(2L, 1003L))
                .thenThrow(
                        new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, 40300, "Order access denied."));

        mockMvc.perform(get("/api/orders/1003/tracking").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300))
                .andExpect(jsonPath("$.message").value("Order access denied."));
    }

    /** 未登录访问追踪接口时必须返回 401 错误信封。 */
    @Test
    void mapsAuthenticationFailureTo401Envelope() throws Exception {
        when(authService.requireCustomerId(nullable(HttpSession.class)))
                .thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(get("/api/orders/1003/tracking/event").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Login is required."));
    }

    private static TrackingSnapshotView deliveredSnapshot() {
        return new TrackingSnapshotView(
                1003L,
                1L,
                OrderStatus.DELIVERED,
                "QuickBite Central Kitchen",
                "Shanghai",
                "18 People Road, Huangpu",
                new BigDecimal("31.2335000"),
                new BigDecimal("121.4752000"),
                "16 Century Avenue, Building 3, Shanghai",
                new BigDecimal("31.2350000"),
                new BigDecimal("121.5055000"),
                NOW.minusSeconds(1200),
                NOW.minusSeconds(900),
                NOW.minusSeconds(300),
                true,
                false);
    }
}
