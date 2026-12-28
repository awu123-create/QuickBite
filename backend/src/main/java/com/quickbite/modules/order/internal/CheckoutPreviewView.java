package com.quickbite.modules.order.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * 结算确认页只读快照：门店与购物车汇总、可选收货地址与默认地址。
 *
 * @param storeId 门店 ID
 * @param storeName 门店名称
 * @param storeOpen 门店当前是否营业
 * @param storeCity 门店城市
 * @param storeAddress 门店街道地址
 * @param openingHours 营业时间文案
 * @param items 本店购物车行
 * @param totalQuantity 商品总件数
 * @param totalAmount 商品总额，等于各行小计之和
 * @param hasUnavailableItems 是否存在已下架菜品
 * @param addresses 当前顾客的收货地址列表，默认地址优先
 * @param defaultAddressId 建议默认选中的地址 ID；地址簿为空时为 {@code null}
 */
public record CheckoutPreviewView(
        long storeId,
        String storeName,
        boolean storeOpen,
        String storeCity,
        String storeAddress,
        String openingHours,
        List<CheckoutItem> items,
        int totalQuantity,
        BigDecimal totalAmount,
        boolean hasUnavailableItems,
        List<CheckoutAddress> addresses,
        Long defaultAddressId) {

    /**
     * 结算确认页展示的购物车行快照。
     *
     * @param itemId 菜品 ID
     * @param categoryId 菜品分类 ID
     * @param name 菜品名称
     * @param description 菜品描述；可空
     * @param price 当前单价
     * @param imageUrl 图片路径；可空
     * @param quantity 加购数量
     * @param lineTotal 行小计
     * @param isAvailable 菜品当前是否可售
     */
    public record CheckoutItem(
            long itemId,
            long categoryId,
            String name,
            String description,
            BigDecimal price,
            String imageUrl,
            int quantity,
            BigDecimal lineTotal,
            boolean isAvailable) {}

    /**
     * 结算确认页可选的顾客收货地址。
     *
     * @param addressId 地址 ID
     * @param label 地址标签
     * @param recipientName 收货人姓名
     * @param recipientPhone 收货人电话
     * @param city 城市
     * @param addressLine 街道门牌
     * @param isDefault 是否为默认地址
     * @param createdAt 创建时间
     * @param updatedAt 最近更新时间
     */
    public record CheckoutAddress(
            long addressId,
            String label,
            String recipientName,
            String recipientPhone,
            String city,
            String addressLine,
            boolean isDefault,
            Instant createdAt,
            Instant updatedAt) {}
}
