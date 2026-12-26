package com.quickbite.modules.delivery.internal;

import com.quickbite.modules.delivery.DeliveryState;
import com.quickbite.modules.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * 商家订单工作台返回的订单快照。
 *
 * @param orderId 订单 ID
 * @param storeId 门店 ID
 * @param status 订单状态
 * @param contactName 下单时的收货人姓名快照
 * @param contactPhone 下单时的联系电话快照
 * @param deliveryAddress 下单时的完整地址快照
 * @param remark 顾客备注，可为 {@code null}
 * @param totalAmount 订单总额
 * @param paymentMethod 付款方式，未付款时为 {@code null}
 * @param paidAt 付款时间，未付款时为 {@code null}
 * @param createdAt 下单时间
 * @param updatedAt 最近更新时间
 * @param items 订单菜品快照
 * @param delivery 配送状态；尚未出餐时为 {@code null}
 */
public record MerchantOrderView(
        long orderId,
        long storeId,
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
        List<OrderItemView> items,
        DeliveryState delivery) {}
