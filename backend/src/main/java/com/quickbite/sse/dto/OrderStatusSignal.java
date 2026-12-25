package com.quickbite.sse.dto;

import java.time.Instant;

/**
 * 通过 SSE 推送的最小订单状态刷新信号。
 *
 * @param orderId 订单 ID
 * @param storeId 订单所属门店 ID
 * @param status 变更后的订单状态
 * @param occurredAt 状态变更发生时间，UTC 时间点
 */
public record OrderStatusSignal(
        long orderId,
        long storeId,
        String status,
        Instant occurredAt
) {
}
