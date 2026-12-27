package com.quickbite.modules.cart;

import java.math.BigDecimal;

/**
 * 锁单事务读取到的购物车快照项。
 *
 * @param cartItemId 购物车行 ID，用于锁单后精确清除
 * @param itemId 菜品 ID
 * @param itemName 菜品名称
 * @param unitPrice 菜品当前成交单价
 * @param quantity 购买数量
 * @param available 菜品当前是否可售
 */
public record CartCheckoutItem(
        long cartItemId, long itemId, String itemName, BigDecimal unitPrice, int quantity, boolean available) {}
