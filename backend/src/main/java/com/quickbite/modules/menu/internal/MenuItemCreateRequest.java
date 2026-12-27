package com.quickbite.modules.menu.internal;

import java.math.BigDecimal;

/**
 * 新增门店菜品请求。
 *
 * @param categoryId 所属分类 ID，必须属于当前授权门店
 * @param name 菜品名称，去除首尾空白后最长 120 字符
 * @param description 菜品描述；空白值写为 {@code null}，最长 500 字符
 * @param price 售价，大于 0 且最多两位小数
 * @param imageUrl 已上传的当前门店菜品图片受控路径；可省略
 * @param isAvailable 是否可售；省略时默认 {@code true}
 */
record MenuItemCreateRequest(
        Long categoryId, String name, String description, BigDecimal price, String imageUrl, Boolean isAvailable) {}
