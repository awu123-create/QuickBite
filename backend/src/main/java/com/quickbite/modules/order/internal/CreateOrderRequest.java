package com.quickbite.modules.order.internal;

/**
 * 从当前门店购物车创建待付款订单的请求。
 *
 * @param storeId 要结算的购物车门店 ID
 * @param addressId 当前顾客拥有的收货地址 ID
 * @param remark 可选订单备注；空白值写为 {@code null}
 */
public record CreateOrderRequest(Long storeId, Long addressId, String remark) {}
