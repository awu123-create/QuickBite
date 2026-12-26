package com.quickbite.modules.courier.internal;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 待抢配送池条目，不包含顾客姓名、电话与订单备注。
 *
 * @param orderId 订单 ID
 * @param storeId 门店 ID
 * @param storeName 门店名称
 * @param storeAddress 门店取餐地址
 * @param deliveryAddress 配送目的地地址
 * @param totalAmount 订单金额
 * @param createdAt 配送单进入待抢池的时间
 */
public record DeliveryPoolItemView(
        long orderId,
        long storeId,
        String storeName,
        String storeAddress,
        String deliveryAddress,
        BigDecimal totalAmount,
        Instant createdAt) {}
