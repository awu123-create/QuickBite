/*
 * 测试数据：
 * - 门店 2 的订单 1012 为 PAID 快照，收货人固定为 Taylor Xu。
 * - 商家会话用户 2 拥有门店 2；未授权时由 AuthService 抛出 403/40300。
 * - GET 请求使用 status=PAID 查询参数；冲突场景使用 POST 接单路径。
 * - SseHub 使用 Spring Web MVC 测试替身，不访问数据库。
 *
 * 期望结果：
 * - 已授权商家的 GET /api/merchant/stores/2/orders 返回 200 和统一成功信封。
 * - 响应 data 数组中包含订单 1012，且服务收到筛选参数 PAID。
 * - 接单状态冲突返回 409，并返回 code=40900 的统一错误信封。
 * - SSE /event 返回 200 长连接并订阅当前门店频道。
 * - 未授权门店返回 403，且不进入订单服务或 SSE 频道。
 * - 共运行 4 个测试，期望 4 个通过。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载商家订单 Controller 和 Spring MVC 基础设施。
 * 2. 准备商家会话、授权校验结果以及服务层快照或 409 业务异常。
 * 3. 使用 MockMvc 发请求并断言 HTTP 状态及 JSON 信封字段。
 */
package com.quickbite.modules.delivery.internal;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.sse.SseHub;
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
 * 验证商家订单后端路由映射、统一成功响应信封和业务冲突映射。
 */
@WebMvcTest(MerchantOrderController.class)
class MerchantOrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private MerchantOrderService merchantOrderService;

    @MockitoBean
    private SseHub sseHub;

    /** 订单快照 GET 路由必须命中后端并返回统一成功信封。 */
    @Test
    void listsOrdersThroughMerchantRoute() throws Exception {
        MockHttpSession session = authorizedSession();
        when(merchantOrderService.listOrders(2L, "PAID")).thenReturn(List.of(orderView()));

        mockMvc.perform(get("/api/merchant/stores/2/orders").session(session).param("status", "PAID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("ok"))
                .andExpect(jsonPath("$.data[0].orderId").value(1012))
                .andExpect(jsonPath("$.data[0].status").value("PAID"))
                .andExpect(jsonPath("$.data[0].contactName").value("Taylor Xu"));

        verify(authService).requireMerchantStore(2L, 2L);
        verify(merchantOrderService).listOrders(2L, "PAID");
    }

    /** 接单状态冲突必须保持 409 HTTP 状态和错误信封。 */
    @Test
    void mapsOrderStateConflictTo409Envelope() throws Exception {
        MockHttpSession session = authorizedSession();
        when(merchantOrderService.acceptOrder(2L, 1015L))
                .thenThrow(MerchantOrderException.conflict("Order is not awaiting merchant acceptance."));

        mockMvc.perform(post("/api/merchant/stores/2/orders/1015/accept").session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900))
                .andExpect(jsonPath("$.message").value("Order is not awaiting merchant acceptance."));
    }

    /** 必须为当前门店建立 SSE 长连接。 */
    @Test
    void streamsStoreOrders() throws Exception {
        MockHttpSession session = authorizedSession();
        when(sseHub.subscribe("merchant:store:2")).thenReturn(new SseEmitter(30000L));

        mockMvc.perform(get("/api/merchant/stores/2/orders/event")
                        .session(session)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted());

        verify(authService).requireMerchantStore(2L, 2L);
        verify(sseHub).subscribe("merchant:store:2");
        verifyNoInteractions(merchantOrderService);
    }

    /** 未授权商家不得读取门店订单。 */
    @Test
    void rejectsUnauthorizedStoreBeforeLoadingOrders() throws Exception {
        MockHttpSession session = authorizedSession();
        doThrow(AuthException.forbidden("Store access is denied."))
                .when(authService)
                .requireMerchantStore(2L, 2L);

        mockMvc.perform(get("/api/merchant/stores/2/orders").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        verifyNoInteractions(merchantOrderService, sseHub);
    }

    private MockHttpSession authorizedSession() {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        return session;
    }

    private static MerchantOrderView orderView() {
        Instant now = Instant.parse("2026-12-25T02:00:00Z");
        return new MerchantOrderView(
                1012L,
                2L,
                OrderStatus.PAID,
                "Taylor Xu",
                "13800001006",
                "99 Changning Road, Shanghai",
                null,
                new BigDecimal("36.00"),
                "WALLET",
                now.minusSeconds(120),
                now.minusSeconds(300),
                now,
                List.of(),
                null);
    }
}
