package com.quickbite.modules.store.internal;

import java.util.List;

/**
 * 顾客首页搜店搜菜返回的门店摘要。
 *
 * @param storeId 门店 ID
 * @param name 门店名称
 * @param cuisineType 菜系；未配置时为 {@code null}
 * @param description 门店简介；未配置时为 {@code null}
 * @param logoUrl 门店图片访问路径；未配置时为 {@code null}
 * @param city 门店所在城市
 * @param address 门店街道地址
 * @param phone 门店联系电话
 * @param openingHours 营业时间说明
 * @param isOpen 当前是否营业
 * @param matchingItems 关键词命中的在售菜品；未按菜品搜索时为空列表
 */
public record StoreSearchView(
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
        List<StoreSearchDishView> matchingItems) {}
