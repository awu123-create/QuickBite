package com.quickbite.modules.store.internal;

import java.math.BigDecimal;

/**
 * 搜店搜菜结果中命中的在售菜品摘要。
 *
 * @param itemId 菜品 ID
 * @param name 菜品名称
 * @param price 当前售价
 * @param imageUrl 菜品图片访问路径；未配置时为 {@code null}
 */
public record StoreSearchDishView(long itemId, String name, BigDecimal price, String imageUrl) {}
