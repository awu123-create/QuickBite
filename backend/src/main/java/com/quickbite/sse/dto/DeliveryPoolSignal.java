package com.quickbite.sse.dto;

import java.time.Instant;

/**
 * 通过 SSE 推送的最小待抢配送池刷新信号。
 *
 * @param orderId 订单 ID
 * @param storeId 订单所属门店 ID
 * @param action 配送池变化动作，取值与 {@link com.quickbite.sse.domain.DeliveryPoolAction} 一致
 * @param occurredAt 变化发生时间，UTC 时间点
 */
public record DeliveryPoolSignal(
        long orderId,
        long storeId,
        String action,
        Instant occurredAt
) {
}
