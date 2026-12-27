package com.quickbite.modules.menu.internal;

/**
 * 修改门店菜单分类请求。
 *
 * @param name 新分类名称；省略时保持原值
 * @param sortOrder 新展示顺序；省略时保持原值
 */
record MenuCategoryUpdateRequest(String name, Integer sortOrder) {}
