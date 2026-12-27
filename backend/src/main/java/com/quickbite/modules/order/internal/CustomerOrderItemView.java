package com.quickbite.modules.order.internal;

import java.math.BigDecimal;

/**
 * 顾客订单详情中的成交明细快照。
 *
 * @param orderItemId 订单明细 ID
 * @param itemId 原菜品 ID；菜品被物理删除后为 {@code null}
 * @param itemName 下单时菜品名称快照
 * @param unitPrice 下单时成交单价
 * @param quantity 购买数量
 */
public record CustomerOrderItemView(
        long orderItemId, Long itemId, String itemName, BigDecimal unitPrice, int quantity) {}
