package com.quickbite.realtime.domain;

/**
 * 订单状态枚举，对应订单表的 {@code status} 字段，是订单状态机的唯一事实来源。
 *
 * <p>正常履约链路为 {@code PENDING_PAYMENT -> PAID -> PREPARING -> READY -> DELIVERING -> DELIVERED}；
 * 未支付订单也可以从 {@code PENDING_PAYMENT} 进入 {@code CANCELLED}。
 */
public enum OrderStatus {
    /** 订单已锁定并等待顾客付款。 */
    PENDING_PAYMENT,

    /** 顾客已付款，等待商家接单。 */
    PAID,

    /** 商家已接单，正在准备餐品。 */
    PREPARING,

    /** 商家已出餐并创建配送单，等待骑手抢单和取餐。 */
    READY,

    /** 骑手已取餐，订单正在配送中。 */
    DELIVERING,

    /** 骑手已确认送达，顾客可以提交评价。 */
    DELIVERED,

    /** 未支付订单已被顾客取消。 */
    CANCELLED
}
