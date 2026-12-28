package com.quickbite.modules.store.internal;

/**
 * 为当前商家账号新增门店的请求。
 *
 * @param name 门店名称
 * @param city 所在城市
 * @param address 街道地址
 * @param phone 联系电话
 * @param openingHours 营业时间
 * @param cuisineType 菜系；可为空
 * @param description 门店简介；可为空
 */
record MerchantStoreCreateRequest(
        String name,
        String city,
        String address,
        String phone,
        String openingHours,
        String cuisineType,
        String description) {}
