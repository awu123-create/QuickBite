package com.quickbite.modules.delivery.internal;

import com.quickbite.modules.delivery.DeliveryPoolChangedEvent;
import com.quickbite.modules.delivery.DeliveryPoolSignal;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.OrderStatusChangedEvent;
import com.quickbite.modules.order.OrderStatusSignal;
import com.quickbite.platform.sse.SseHub;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 在业务事务提交后，将订单与配送池领域事件路由到对应 SSE 频道。
 */
@Component
public class SseNotificationListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(SseNotificationListener.class);
    private static final Set<String> MERCHANT_STATUSES = Set.of(
            OrderStatus.PAID.name(),
            OrderStatus.PREPARING.name(),
            OrderStatus.READY.name(),
            OrderStatus.DELIVERING.name(),
            OrderStatus.DELIVERED.name());

    private final SseHub sseHub;

    /**
     * @param sseHub SSE 频道管理器
     */
    public SseNotificationListener(SseHub sseHub) {
        this.sseHub = sseHub;
    }

    /**
     * 将订单状态变化广播给顾客订单频道和符合条件的商家门店频道。
     *
     * @param event 订单状态变化事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        OrderStatusSignal signal =
                new OrderStatusSignal(event.orderId(), event.storeId(), event.status(), event.occurredAt());
        broadcast(SseHub.customerOrderChannel(event.orderId()), "order-status", signal);
        if (MERCHANT_STATUSES.contains(event.status())) {
            broadcast(SseHub.merchantStoreChannel(event.storeId()), "order-status", signal);
        }
    }

    /**
     * 将配送池变化广播给所有在线骑手频道。
     *
     * @param event 配送池变化事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
    public void onDeliveryPoolChanged(DeliveryPoolChangedEvent event) {
        DeliveryPoolSignal signal =
                new DeliveryPoolSignal(event.orderId(), event.storeId(), event.action(), event.occurredAt());
        broadcast(SseHub.courierPoolChannel(), "delivery-pool", signal);
    }

    private void broadcast(String channel, String eventName, Object signal) {
        try {
            sseHub.broadcast(channel, eventName, signal);
        } catch (RuntimeException exception) {
            LOGGER.warn(
                    "Failed to broadcast SSE event {} on {}: {}",
                    eventName,
                    channel,
                    exception.getClass().getSimpleName());
        }
    }
}
