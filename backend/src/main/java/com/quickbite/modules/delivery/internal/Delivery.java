package com.quickbite.modules.delivery.internal;

import java.time.Instant;

/**
 * 配送任务，对应关系表 {@code delivery}。
 *
 * <p>每个订单最多对应一条配送记录，因此订单 ID 同时作为配送表主键。配送进度不保存独立状态字段，
 * 而是由订单状态与分配、取餐、送达三个时间字段共同表达。
 *
 * @param orderId 订单 ID，主键，同时关联订单表的主键
 * @param courierId 抢单成功的骑手用户 ID；尚未被抢单时为 {@code null}
 * @param assignedAt 骑手抢单并绑定配送任务的时间；尚未分配时为 {@code null}
 * @param pickedUpAt 骑手到店取餐的时间；尚未取餐时为 {@code null}
 * @param deliveredAt 骑手确认送达的时间；尚未送达时为 {@code null}
 * @param createdAt 配送记录创建时间
 * @param updatedAt 配送记录最近一次更新时间
 */
public record Delivery(
        long orderId,
        Long courierId,
        Instant assignedAt,
        Instant pickedUpAt,
        Instant deliveredAt,
        Instant createdAt,
        Instant updatedAt) {}
