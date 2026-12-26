package com.quickbite.modules.delivery;

import com.quickbite.modules.order.OrderStatus;
import java.time.Instant;

/**
 * 单个订单的配送执行状态，由订单状态与配送时间戳共同表达。
 *
 * @param orderId 订单 ID
 * @param status 订单当前状态
 * @param courierId 抢单骑手 ID；未分配时为 {@code null}
 * @param assignedAt 抢单绑定时间；未分配时为 {@code null}
 * @param pickedUpAt 到店取餐时间；未取餐时为 {@code null}
 * @param deliveredAt 确认送达时间；未送达时为 {@code null}
 * @param updatedAt 配送记录最近更新时间
 */
public record DeliveryState(
        long orderId,
        OrderStatus status,
        Long courierId,
        Instant assignedAt,
        Instant pickedUpAt,
        Instant deliveredAt,
        Instant updatedAt) {}
