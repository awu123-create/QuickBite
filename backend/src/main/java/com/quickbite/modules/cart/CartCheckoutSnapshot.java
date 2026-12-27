package com.quickbite.modules.cart;

import java.util.List;

/**
 * 指定门店在当前顾客锁单事务中的购物车快照。
 *
 * @param storeId 门店 ID
 * @param storeOpen 门店当前是否营业
 * @param items 本店已锁定的购物车项
 */
public record CartCheckoutSnapshot(long storeId, boolean storeOpen, List<CartCheckoutItem> items) {}
