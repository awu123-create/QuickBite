/*
 * 测试数据：
 * - 当前会话用户固定为骑手 3；AuthService 替身返回 userId=3。
 * - 骑手资料为 EBIKE、听单中、在途单 1 张；更新后的资料为 MOTORCYCLE、听单中。
 * - 订单 1010 的配送状态为 READY、已分配骑手 3；配送池 SSE 订阅频道为 courier:pool。
 * - 冲突场景由服务抛出 409/40900；未登录场景由认证服务抛出 401/40100。
 *
 * 期望结果：
 * - GET /api/couriers/me 与 GET /api/couriers/me/orders 使用会话骑手身份并返回统一成功信封。
 * - PATCH /api/couriers/me 解析车型与听单状态后调用服务；畸形 JSON 返回 400/40000。
 * - POST 抢单路由返回最新配送状态；业务冲突保持 409/40900。
 * - 认证服务抛出的 401 能通过平台异常基类映射为统一错误信封。
 * - 配送池 SSE /event 经鉴权后返回长连接并订阅 courier:pool。
 * - 共运行 8 个测试，期望 8 个通过。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载骑手 Controller 与 Spring MVC 基础设施。
 * 2. 模拟 AuthService、CourierService 和 SseHub 的返回值或异常。
 * 3. 使用 MockMvc 发送请求并断言 HTTP 状态、统一 JSON 信封、会话用户与异步 SSE。
 */
package com.quickbite.modules.courier.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.modules.courier.VehicleType;
import com.quickbite.modules.delivery.DeliveryState;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.sse.SseHub;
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
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 验证骑手接口路由、会话鉴权接线、错误信封与配送池 SSE 契约。
 */
@WebMvcTest(CourierController.class)
class CourierControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-26T07:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private CourierService courierService;

    @MockitoBean
    private SseHub sseHub;

    /** 当前会话骑手查询资料时必须返回统一成功信封。 */
    @Test
    void returnsCourierProfileFromSession() throws Exception {
        MockHttpSession session = courierSession();
        when(authService.requireCourierId(session)).thenReturn(3L);
        when(courierService.getProfile(3L)).thenReturn(profile(VehicleType.EBIKE, 1L));

        mockMvc.perform(get("/api/couriers/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("ok"))
                .andExpect(jsonPath("$.data.userId").value(3))
                .andExpect(jsonPath("$.data.vehicleType").value("EBIKE"))
                .andExpect(jsonPath("$.data.isAvailable").value(true))
                .andExpect(jsonPath("$.data.activeOrderCount").value(1));
    }

    /** PATCH 路由必须解析部分更新并返回修改后的资料。 */
    @Test
    void updatesCourierProfileThroughPatch() throws Exception {
        MockHttpSession session = courierSession();
        when(authService.requireCourierId(session)).thenReturn(3L);
        when(courierService.updateProfile(anyLong(), any(CourierUpdateRequest.class)))
                .thenReturn(profile(VehicleType.MOTORCYCLE, 1L));

        mockMvc.perform(
                        patch("/api/couriers/me")
                                .session(session)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "vehicleType": "MOTORCYCLE",
                                          "isAvailable": true
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.vehicleType").value("MOTORCYCLE"));
    }

    /** 畸形车型或 JSON 必须在 Controller 层返回 400 错误信封。 */
    @Test
    void mapsMalformedProfileRequestTo400Envelope() throws Exception {
        MockHttpSession session = courierSession();
        when(authService.requireCourierId(session)).thenReturn(3L);

        mockMvc.perform(patch("/api/couriers/me")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.message").value("Invalid request."));

        verifyNoInteractions(courierService);
    }

    /** 抢单路由必须使用会话骑手 ID 并返回最新配送状态。 */
    @Test
    void claimsDeliveryAndReturnsDeliveryState() throws Exception {
        MockHttpSession session = courierSession();
        when(authService.requireCourierId(session)).thenReturn(3L);
        when(courierService.claimDelivery(3L, 1010L)).thenReturn(claimedState());

        mockMvc.perform(post("/api/couriers/me/orders/1010/claim").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderId").value(1010))
                .andExpect(jsonPath("$.data.status").value("READY"))
                .andExpect(jsonPath("$.data.courierId").value(3));
    }

    /** 骑手订单列表必须返回当前骑手的在途履约快照。 */
    @Test
    void listsCourierOrdersForAuthenticatedCourier() throws Exception {
        MockHttpSession session = courierSession();
        when(authService.requireCourierId(session)).thenReturn(3L);
        when(courierService.listOrders(3L)).thenReturn(List.of(activeOrder()));

        mockMvc.perform(get("/api/couriers/me/orders").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].orderId").value(1011))
                .andExpect(jsonPath("$.data[0].status").value("DELIVERING"))
                .andExpect(jsonPath("$.data[0].deliveryAddress").value("321 Huaihai Middle Road, Shanghai"));
    }

    /** 骑手业务冲突必须保持 409 HTTP 状态与稳定错误码。 */
    @Test
    void mapsCourierConflictTo409Envelope() throws Exception {
        MockHttpSession session = courierSession();
        when(authService.requireCourierId(session)).thenReturn(3L);
        when(courierService.claimDelivery(3L, 1010L))
                .thenThrow(CourierException.conflict("Delivery is no longer available to claim."));

        mockMvc.perform(post("/api/couriers/me/orders/1010/claim").session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900))
                .andExpect(jsonPath("$.message").value("Delivery is no longer available to claim."));
    }

    /** 认证服务抛出的 401 必须通过统一异常基类映射为错误信封。 */
    @Test
    void mapsAuthenticationFailureTo401Envelope() throws Exception {
        when(authService.requireCourierId(nullable(HttpSession.class)))
                .thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(get("/api/couriers/me/delivery-pool/event").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Login is required."));

        verifyNoInteractions(courierService, sseHub);
    }

    /** 已登录骑手订阅配送池 SSE 时必须建立长连接并加入 courier:pool。 */
    @Test
    void streamsDeliveryPoolForAuthenticatedCourier() throws Exception {
        MockHttpSession session = courierSession();
        when(authService.requireCourierId(session)).thenReturn(3L);
        when(sseHub.subscribe("courier:pool")).thenReturn(new SseEmitter(30000L));

        mockMvc.perform(get("/api/couriers/me/delivery-pool/event")
                        .session(session)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted());

        verify(sseHub).subscribe("courier:pool");
        verifyNoInteractions(courierService);
    }

    private static MockHttpSession courierSession() {
        return new MockHttpSession();
    }

    private static CourierProfileView profile(VehicleType vehicleType, long activeOrderCount) {
        return new CourierProfileView(3L, vehicleType, true, activeOrderCount, NOW.minusSeconds(3600), NOW);
    }

    private static DeliveryState claimedState() {
        return new DeliveryState(1010L, OrderStatus.READY, 3L, NOW, null, null, NOW);
    }

    private static CourierOrderView activeOrder() {
        return new CourierOrderView(
                1011L,
                1L,
                "QuickBite Central Kitchen",
                "18 People Road, Huangpu",
                "321 Huaihai Middle Road, Shanghai",
                null,
                OrderStatus.DELIVERING,
                new BigDecimal("38.00"),
                NOW.minusSeconds(180),
                NOW.minusSeconds(60),
                null,
                NOW);
    }
}
