package com.quickbite.platform.session;

/**
 * 登录会话中的当前角色，合法取值与 {@code user_role.role} 保持一致。
 */
public enum SessionRole {
    /** 顾客，可下单、支付、追踪订单并评价。 */
    CUSTOMER,

    /** 商家，可管理授权门店的菜单与订单履约。 */
    MERCHANT,

    /** 骑手，可维护听单状态并抢单、取餐、确认送达。 */
    COURIER
}
