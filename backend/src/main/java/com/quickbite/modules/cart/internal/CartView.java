package com.quickbite.modules.cart.internal;

import java.math.BigDecimal;
import java.util.List;

/**
 * 当前顾客在指定门店的购物车视图。
 *
 * @param storeId 门店 ID
 * @param storeName 门店名称
 * @param storeOpen 门店是否营业
 * @param items 本店购物车项
 * @param subtotal 本店购物车合计金额
 * @param totalQuantity 本店购物车总件数
 */
public record CartView(
        long storeId,
        String storeName,
        boolean storeOpen,
        List<CartItemView> items,
        BigDecimal subtotal,
        int totalQuantity) {

    /**
     * 单个购物车项。
     *
     * @param itemId 菜品 ID
     * @param categoryId 所属分类 ID
     * @param name 菜品名称
     * @param description 菜品描述；可空
     * @param price 当前单价
     * @param imageUrl 图片路径；可空
     * @param quantity 数量
     * @param lineTotal 当前单价乘数量
     * @param isAvailable 菜品当前是否可售
     */
    public record CartItemView(
            long itemId,
            long categoryId,
            String name,
            String description,
            BigDecimal price,
            String imageUrl,
            int quantity,
            BigDecimal lineTotal,
            boolean isAvailable) {}
}
