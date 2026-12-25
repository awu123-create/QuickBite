package com.quickbite.sse.dto;

import java.math.BigDecimal;

/**
 * 商家订单工作台使用的订单明细快照。
 *
 * @param itemId 原菜品 ID；菜品被物理删除后为 {@code null}
 * @param itemName 下单时菜名快照
 * @param unitPrice 下单时成交单价快照
 * @param quantity 下单数量
 */
public record OrderItemView(
        Long itemId,
        String itemName,
        BigDecimal unitPrice,
        int quantity
) {
}
