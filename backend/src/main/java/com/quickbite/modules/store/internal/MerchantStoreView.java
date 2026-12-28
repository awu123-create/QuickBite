package com.quickbite.modules.store.internal;

/**
 * 当前商家可管理的门店资料。
 *
 * @param storeId 门店 ID
 * @param name 门店名称
 * @param cuisineType 菜系；可空
 * @param description 门店简介；可空
 * @param logoUrl 门店图片路径；可空
 * @param city 所在城市
 * @param address 街道地址
 * @param phone 联系电话
 * @param openingHours 营业时间
 * @param isOpen 当前是否营业
 */
public record MerchantStoreView(
        long storeId,
        String name,
        String cuisineType,
        String description,
        String logoUrl,
        String city,
        String address,
        String phone,
        String openingHours,
        boolean isOpen) {}
