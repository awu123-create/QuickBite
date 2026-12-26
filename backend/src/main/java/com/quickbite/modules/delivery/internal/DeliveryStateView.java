package com.quickbite.modules.delivery.internal;

import com.quickbite.modules.order.OrderStatus;
import java.time.Instant;

/**
 * 商家订单快照中的配送执行状态。
 *
 * @param orderId 订单 ID
 * @param status 订单当前状态
 * @param courierId 抢单骑手 ID；未抢单时为 {@code null}
 * @param assignedAt 抢单分配时间；未分配时为 {@code null}
 * @param pickedUpAt 取餐时间；未取餐时为 {@code null}
 * @param deliveredAt 送达时间；未送达时为 {@code null}
 * @param updatedAt 配送或订单最近更新时间
 */
public record DeliveryStateView(
        long orderId,
        OrderStatus status,
        Long courierId,
        Instant assignedAt,
        Instant pickedUpAt,
        Instant deliveredAt,
        Instant updatedAt) {}
