package com.quickbite.modules.courier.internal;

import com.quickbite.modules.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * 当前骑手已分配订单的履约快照。
 *
 * @param orderId 订单 ID
 * @param storeId 门店 ID
 * @param storeName 门店名称
 * @param storeAddress 门店取餐地址
 * @param deliveryAddress 配送目的地地址
 * @param remark 顾客备注，可为 {@code null}
 * @param status 订单当前状态
 * @param totalAmount 订单金额
 * @param assignedAt 抢单绑定时间
 * @param pickedUpAt 取餐时间；未取餐时为 {@code null}
 * @param deliveredAt 送达时间；未送达时为 {@code null}
 * @param updatedAt 配送记录最近更新时间
 */
public record CourierOrderView(
        long orderId,
        long storeId,
        String storeName,
        String storeAddress,
        String deliveryAddress,
        String remark,
        OrderStatus status,
        BigDecimal totalAmount,
        Instant assignedAt,
        Instant pickedUpAt,
        Instant deliveredAt,
        Instant updatedAt) {}
