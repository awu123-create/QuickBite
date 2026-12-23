package com.quickbite.realtime.event;

import java.time.Instant;

/**
 * 订单状态变更领域事件。
 *
 * <p>由订单相关事务在状态更新成功后发布，供 SSE 通知模块在事务提交后向商家门店频道
 * 和顾客订单频道广播最小刷新信号。事件不携带顾客电话、地址等敏感快照信息。
 *
 * @param orderId 发生状态变更的订单 ID
 * @param storeId 订单所属门店 ID，用于定位对应商家的 SSE 频道
 * @param status 变更后的订单状态名称，取值与 {@link com.quickbite.realtime.domain.OrderStatus} 一致
 * @param occurredAt 状态变更发生时间，使用 UTC 时间点 {@link Instant}
 */
public record OrderStatusChangedEvent(
        long orderId,
        long storeId,
        String status,
        Instant occurredAt
) {
}
