package com.quickbite.realtime.event;

import java.time.Instant;

/**
 * 骑手待抢配送池变更领域事件。
 *
 * <p>商家出餐创建配送单或骑手抢单成功时发布，事务提交后由 SSE 通知模块广播给在线骑手，
 * 触发待抢配送池刷新。事件不携带顾客电话、地址和备注等敏感信息。
 *
 * @param orderId 配送单对应的订单 ID
 * @param storeId 订单所属门店 ID
 * @param action 配送池变更动作名称，取值与
 *               {@link com.quickbite.realtime.domain.DeliveryPoolAction} 一致
 * @param occurredAt 变更发生时间，使用 UTC 时间点 {@link Instant}
 */
public record DeliveryPoolChangedEvent(
        long orderId,
        long storeId,
        String action,
        Instant occurredAt
) {
}
