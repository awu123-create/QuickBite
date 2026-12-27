package com.quickbite.modules.order.internal;

import com.quickbite.modules.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * 当前顾客订单详情，用于确认页、收银台与订单操作。
 *
 * @param orderId 订单 ID
 * @param storeId 门店 ID
 * @param storeName 下单门店名称
 * @param status 订单当前状态
 * @param contactName 下单时收货人姓名快照
 * @param contactPhone 下单时收货人电话快照
 * @param deliveryAddress 下单时完整收货地址快照
 * @param remark 下单备注；未填写时为 {@code null}
 * @param totalAmount 订单总额
 * @param paymentMethod 支付方式；未付款时为 {@code null}
 * @param paidAt 付款时间；未付款时为 {@code null}
 * @param createdAt 下单时间
 * @param updatedAt 最近更新时间
 * @param items 订单明细快照
 */
public record CustomerOrderDetailView(
        long orderId,
        long storeId,
        String storeName,
        OrderStatus status,
        String contactName,
        String contactPhone,
        String deliveryAddress,
        String remark,
        BigDecimal totalAmount,
        String paymentMethod,
        Instant paidAt,
        Instant createdAt,
        Instant updatedAt,
        List<CustomerOrderItemView> items) {}
