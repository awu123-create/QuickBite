package com.quickbite.modules.menu.internal;

/**
 * 新增门店菜单分类请求。
 *
 * @param name 分类名称，去除首尾空白后最长 80 字符
 * @param parentId 父分类 ID；一级分类为 {@code null}
 * @param sortOrder 展示顺序，非负整数；省略时为 0
 */
record MenuCategoryCreateRequest(String name, Long parentId, Integer sortOrder) {}
