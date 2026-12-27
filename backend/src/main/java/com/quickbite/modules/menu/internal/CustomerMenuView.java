package com.quickbite.modules.menu.internal;

import java.math.BigDecimal;
import java.util.List;

/**
 * 顾客门店菜单视图，包含门店信息、分类树与菜品状态。
 *
 * @param storeId 门店 ID
 * @param name 门店名称
 * @param cuisineType 菜系；可空
 * @param description 门店简介；可空
 * @param logoUrl 门店图片路径；可空
 * @param city 城市
 * @param address 街道地址
 * @param phone 联系电话
 * @param openingHours 营业时间
 * @param isOpen 当前是否营业
 * @param categories 门店全部分类
 * @param items 门店全部菜品及可售状态
 */
public record CustomerMenuView(
        long storeId,
        String name,
        String cuisineType,
        String description,
        String logoUrl,
        String city,
        String address,
        String phone,
        String openingHours,
        boolean isOpen,
        List<MenuCategoryView> categories,
        List<StoreMenuItemView> items) {

    /**
     * 顾客菜单分类。
     *
     * @param categoryId 分类 ID
     * @param name 分类名称
     * @param parentId 父分类 ID；一级分类为 {@code null}
     * @param sortOrder 排序值，非负
     */
    public record MenuCategoryView(long categoryId, String name, Long parentId, int sortOrder) {}

    /**
     * 顾客菜单菜品。
     *
     * @param itemId 菜品 ID
     * @param categoryId 所属分类 ID
     * @param name 菜品名称
     * @param description 菜品描述；可空
     * @param price 当前售价
     * @param imageUrl 图片路径；可空
     * @param isAvailable 是否可售
     */
    public record StoreMenuItemView(
            long itemId,
            long categoryId,
            String name,
            String description,
            BigDecimal price,
            String imageUrl,
            boolean isAvailable) {}
}
