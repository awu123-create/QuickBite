package com.quickbite.modules.menu.internal;

import java.math.BigDecimal;

/**
 * 修改门店菜品请求；除图片与描述外，字段为 {@code null} 时均保持原值。
 *
 * @param categoryId 新所属分类 ID；省略时保持原值
 * @param name 新菜品名称；省略时保持原值
 * @param description 新描述；{@code null} 保持原值，空字符串清除
 * @param price 新售价；省略时保持原值
 * @param imageUrl 新图片路径；{@code null} 保持原值，空字符串清除
 * @param isAvailable 新可售状态；省略时保持原值
 */
record MenuItemUpdateRequest(
        Long categoryId, String name, String description, BigDecimal price, String imageUrl, Boolean isAvailable) {}
