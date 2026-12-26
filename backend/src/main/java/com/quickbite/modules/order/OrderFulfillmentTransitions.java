package com.quickbite.modules.order;

/**
 * 订单模块对外暴露的商家履约状态条件流转端口。
 *
 * <p>确保 {@code orders} 表的所有写操作均封装在 {@code modules.order} 归属模块内部，
 * 供下游履约模块在同一本地事务内原子推进订单状态。
 */
public interface OrderFulfillmentTransitions {

    /**
     * 条件推进订单状态 {@code PAID -> PREPARING}。
     *
     * @param storeId 门店 ID
     * @param orderId 订单 ID
     * @return 仅当门店和前置状态均匹配且影响一行时返回 {@code true}
     */
    boolean acceptOrder(long storeId, long orderId);

    /**
     * 条件推进订单状态 {@code PREPARING -> READY}。
     *
     * @param storeId 门店 ID
     * @param orderId 订单 ID
     * @return 仅当门店和前置状态均匹配且影响一行时返回 {@code true}
     */
    boolean markReady(long storeId, long orderId);

    /**
     * 条件推进骑手取餐后的订单状态 {@code READY -> DELIVERING}。
     *
     * @param orderId 订单 ID
     * @return 仅当前置状态为 {@code READY} 且影响一行时返回 {@code true}
     */
    boolean startDelivery(long orderId);

    /**
     * 条件推进骑手确认送达后的订单状态 {@code DELIVERING -> DELIVERED}。
     *
     * @param orderId 订单 ID
     * @return 仅当前置状态为 {@code DELIVERING} 且影响一行时返回 {@code true}
     */
    boolean completeDelivery(long orderId);

    /**
     * 判断订单是否存在且属于指定门店，不限制订单状态。
     *
     * @param storeId 门店 ID
     * @param orderId 订单 ID
     * @return 门店下存在该订单时返回 {@code true}
     */
    boolean orderExists(long storeId, long orderId);
}
