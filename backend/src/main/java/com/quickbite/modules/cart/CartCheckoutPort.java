package com.quickbite.modules.cart;

import java.util.List;

/**
 * 购物车模块向订单锁单事务公开的最小端口。
 *
 * <p>订单模块通过此端口锁定与清理购物车行，确保 {@code cart_item} 仍只由购物车模块写入。
 */
public interface CartCheckoutPort {

    /**
     * 锁定当前顾客在指定门店的购物车行并读取锁单快照。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 购物车快照
     */
    CartCheckoutSnapshot lockForCheckout(long userId, long storeId);

    /**
     * 删除锁单时已读取的购物车行，不触碰并发新增的其他行。
     *
     * @param userId 当前顾客用户 ID
     * @param cartItemIds 已锁定的购物车行 ID
     */
    void removeLockedItems(long userId, List<Long> cartItemIds);
}
