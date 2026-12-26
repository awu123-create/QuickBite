package com.quickbite.platform.session;

/**
 * 登录会话中的用户角色，与 {@code app_user.role} 的合法取值保持一致。
 */
public enum SessionRole {
    /** 顾客，可下单、支付、追踪订单并评价。 */
    CUSTOMER,

    /** 商家，可管理授权门店的菜单与订单履约。 */
    MERCHANT,

    /** 骑手，可维护听单状态并抢单、取餐、确认送达。 */
    COURIER
}
