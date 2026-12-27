package com.quickbite.modules.order.internal;

/**
 * 支付待付款订单请求。
 *
 * @param paymentMethod 支付方式，取值为 {@code CARD}、{@code WALLET} 或 {@code CASH}
 */
public record PayOrderRequest(String paymentMethod) {}
