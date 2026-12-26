package com.quickbite.modules.delivery;

import java.util.Optional;

/**
 * 配送模块对外暴露的履约状态读写端口。
 *
 * <p>配送表的写操作全部封装在配送模块内部；骑手服务通过该端口完成抢单、取餐和送达，
 * 并在同一事务内读取最新配送状态。
 */
public interface DeliveryFulfillment {

    /**
     * 查询订单对应的最新配送状态。
     *
     * @param orderId 订单 ID
     * @return 订单及配送记录均存在时返回配送状态，否则为空
     */
    Optional<DeliveryState> findDeliveryState(long orderId);

    /**
     * 判断订单是否存在配送记录。
     *
     * @param orderId 订单 ID
     * @return 存在配送记录时返回 {@code true}
     */
    boolean deliveryExists(long orderId);

    /**
     * 原子领取尚未分配的配送任务。
     *
     * @param orderId 订单 ID
     * @param courierId 骑手用户 ID
     * @return 仅当配送任务仍未被领取且影响一行时返回 {@code true}
     */
    boolean claim(long orderId, long courierId);

    /**
     * 条件写入取餐时间。
     *
     * @param orderId 订单 ID
     * @param courierId 骑手用户 ID
     * @return 仅当任务归属骑手、订单为 {@code READY} 且影响一行时返回 {@code true}
     */
    boolean markPickedUp(long orderId, long courierId);

    /**
     * 条件写入送达时间。
     *
     * @param orderId 订单 ID
     * @param courierId 骑手用户 ID
     * @return 仅当任务归属骑手、订单为 {@code DELIVERING} 且影响一行时返回 {@code true}
     */
    boolean markDelivered(long orderId, long courierId);
}
