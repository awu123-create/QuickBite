/*
 * 测试数据：
 * - 订单状态事件使用订单 1012、门店 2、UTC 时间 2026-12-26T03:00:00Z。
 * - 分别构造 status=PAID 和 status=CANCELLED 的 OrderStatusChangedEvent。
 * - 配送池事件使用订单 1015、门店 2、action=CREATED。
 * - SseHub 使用 Mockito 替身，不建立真实 HTTP 长连接。
 *
 * 期望结果：
 * - PAID 状态信号同时发往 customer:order:1012 和 merchant:store:2。
 * - CANCELLED 状态信号只发往顾客订单频道，不发往商家频道。
 * - DeliveryPoolChangedEvent 只发往 courier:pool。
 * - SseHub 广播抛出运行时异常时，监听器吞掉异常而不向事务调用方传播。
 *
 * 测试过程：
 * 1. 创建 Mockito SseHub 和被测试监听器。
 * 2. 直接调用事务监听方法，检查频道、事件名和最小信号负载。
 * 3. 配置广播异常并断言调用不抛出异常。
 */
package com.quickbite.modules.delivery.internal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.quickbite.modules.delivery.DeliveryPoolChangedEvent;
import com.quickbite.modules.delivery.DeliveryPoolSignal;
import com.quickbite.modules.order.OrderStatusChangedEvent;
import com.quickbite.modules.order.OrderStatusSignal;
import com.quickbite.platform.sse.SseHub;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 验证事务提交后领域事件到 SSE 频道与最小负载的路由契约。
 */
class SseNotificationListenerTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-12-26T03:00:00Z");

    private SseHub sseHub;
    private SseNotificationListener listener;

    /** 初始化使用模拟 SseHub 的监听器。 */
    @BeforeEach
    void setUp() {
        sseHub = mock(SseHub.class);
        listener = new SseNotificationListener(sseHub);
    }

    /** PAID 状态必须同时通知顾客订单频道和商家门店频道。 */
    @Test
    void broadcastsPaidOrderToCustomerAndMerchantChannels() {
        OrderStatusChangedEvent event = new OrderStatusChangedEvent(1012L, 2L, "PAID", OCCURRED_AT);
        OrderStatusSignal signal = new OrderStatusSignal(1012L, 2L, "PAID", OCCURRED_AT);

        listener.onOrderStatusChanged(event);

        verify(sseHub).broadcast("customer:order:1012", "order-status", signal);
        verify(sseHub).broadcast("merchant:store:2", "order-status", signal);
    }

    /** 未付款取消只进入顾客频道，不能污染商家工作台。 */
    @Test
    void broadcastsCancelledOrderOnlyToCustomerChannel() {
        OrderStatusChangedEvent event = new OrderStatusChangedEvent(1013L, 1L, "CANCELLED", OCCURRED_AT);
        OrderStatusSignal signal = new OrderStatusSignal(1013L, 1L, "CANCELLED", OCCURRED_AT);

        listener.onOrderStatusChanged(event);

        verify(sseHub).broadcast("customer:order:1013", "order-status", signal);
        verify(sseHub, never()).broadcast("merchant:store:1", "order-status", signal);
    }

    /** 配送池变化只通知骑手池，不携带顾客敏感信息。 */
    @Test
    void broadcastsDeliveryPoolOnlyToCourierPool() {
        DeliveryPoolChangedEvent event = new DeliveryPoolChangedEvent(1015L, 2L, "CREATED", OCCURRED_AT);
        DeliveryPoolSignal signal = new DeliveryPoolSignal(1015L, 2L, "CREATED", OCCURRED_AT);

        listener.onDeliveryPoolChanged(event);

        verify(sseHub).broadcast("courier:pool", "delivery-pool", signal);
    }

    /** 广播基础设施异常不得向已经提交的业务事务调用方传播。 */
    @Test
    void swallowsBroadcastFailure() {
        doThrow(new IllegalStateException("broken hub")).when(sseHub).broadcast(anyString(), anyString(), any());
        OrderStatusChangedEvent event = new OrderStatusChangedEvent(1012L, 2L, "PAID", OCCURRED_AT);

        assertDoesNotThrow(() -> listener.onOrderStatusChanged(event));
    }
}
