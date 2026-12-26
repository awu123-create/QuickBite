/*
 * 测试数据：
 * - 门店 2 的订单 1012 为 PAID 快照，收货人固定为 Taylor Xu。
 * - GET 请求使用 status=PAID 查询参数；冲突场景使用 POST 接单路径。
 * - SseHub 使用 Spring Web MVC 测试替身，不访问数据库。
 *
 * 期望结果：
 * - GET /api/merchant/stores/2/orders 映射到后端 Controller，返回 200 和统一成功信封。
 * - 响应 data 数组中包含订单 1012，且服务收到筛选参数 PAID。
 * - 接单状态冲突返回 409，并返回 code=40900 的统一错误信封。
 * - SSE /event 返回 200 长连接并订阅当前门店频道。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载商家订单 Controller 和 Spring MVC 基础设施。
 * 2. 准备服务层返回快照或抛出 409 业务异常。
 * 3. 使用 MockMvc 发请求并断言 HTTP 状态及 JSON 信封字段。
 */
package com.quickbite.modules.delivery.internal;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.sse.SseHub;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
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
    private MerchantOrderService merchantOrderService;

    @MockitoBean
    private SseHub sseHub;

    /** 订单快照 GET 路由必须命中后端并返回统一成功信封。 */
    @Test
    void listsOrdersThroughMerchantRoute() throws Exception {
        when(merchantOrderService.listOrders(2L, "PAID")).thenReturn(List.of(orderView()));

        mockMvc.perform(get("/api/merchant/stores/2/orders").param("status", "PAID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("ok"))
                .andExpect(jsonPath("$.data[0].orderId").value(1012))
                .andExpect(jsonPath("$.data[0].status").value("PAID"))
                .andExpect(jsonPath("$.data[0].contactName").value("Taylor Xu"));

        verify(merchantOrderService).listOrders(2L, "PAID");
    }

    /** 接单状态冲突必须保持 409 HTTP 状态和错误信封。 */
    @Test
    void mapsOrderStateConflictTo409Envelope() throws Exception {
        when(merchantOrderService.acceptOrder(2L, 1015L))
                .thenThrow(MerchantOrderException.conflict("Order is not awaiting merchant acceptance."));

        mockMvc.perform(post("/api/merchant/stores/2/orders/1015/accept"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900))
                .andExpect(jsonPath("$.message").value("Order is not awaiting merchant acceptance."));
    }

    /** 必须为当前门店建立 SSE 长连接。 */
    @Test
    void streamsStoreOrders() throws Exception {
        when(sseHub.subscribe("merchant:store:2")).thenReturn(new SseEmitter(30000L));

        mockMvc.perform(get("/api/merchant/stores/2/orders/event").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted());

        verify(sseHub).subscribe("merchant:store:2");
        verifyNoInteractions(merchantOrderService);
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
