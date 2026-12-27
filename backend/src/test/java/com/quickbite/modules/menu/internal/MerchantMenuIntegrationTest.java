/*
 * 测试数据：
 * - V4 种子门店 1 属于商家 2，并已有 Rice Bowls 分类与在售菜品。
 * - 测试新建一级分类 "Integration Specials" 与菜品 "Integration Bowl"，售价 19.90，
 *   绑定 quickbite-media/items/1/aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa.jpg。
 * - 更新场景将描述清空、售价改为 21.50、图片清空并下架；越权场景使用门店 2 图片前缀。
 * - 使用 Spring Boot 完整上下文与真实 MySQL 8.4；仅在 QUICKBITE_IT=true 时运行，测试事务回滚。
 *
 * 期望结果：
 * - 分类和菜品可在真实 MySQL 写入并出现在最新完整菜单快照。
 * - 图片路径严格保存受控 menu_item.image_url，更新可在同一事务内清空并切换可售状态。
 * - 分类存在菜品时删除返回 409；删除菜品后可物理删除空分类。
 * - 绑定其他门店图片路径返回 400，且不新增菜品。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 在全新 MySQL 8.4 库执行 V1-V6 迁移。
 * 2. 通过 MerchantMenuService 新增、查询、编辑并删除分类与菜品。
 * 3. 断言每一步返回快照和异常状态，不启动 MinIO。
 */
package com.quickbite.modules.menu.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

/**
 * 验证商家菜单分类、菜品与图片受控路径在真实 MySQL 上的事务闭环。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")
class MerchantMenuIntegrationTest {

    private static final String OWN_IMAGE = "quickbite-media/items/1/aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa.jpg";
    private static final String FOREIGN_IMAGE = "quickbite-media/items/2/bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb.jpg";

    @Autowired
    private MerchantMenuService merchantMenuService;

    /** 商家必须能完成分类和菜品的真实 MySQL 增删改查与图片字段更新。 */
    @Test
    void managesCategoryItemAndControlledImageInRealDatabase() {
        CustomerMenuView afterCategory =
                merchantMenuService.createCategory(1L, new MenuCategoryCreateRequest("Integration Specials", null, 99));
        CustomerMenuView.MenuCategoryView category = afterCategory.categories().stream()
                .filter(value -> value.name().equals("Integration Specials"))
                .findFirst()
                .orElseThrow();

        CustomerMenuView afterCreate = merchantMenuService.createItem(
                1L,
                new MenuItemCreateRequest(
                        category.categoryId(),
                        "Integration Bowl",
                        "Created by integration test",
                        new BigDecimal("19.90"),
                        OWN_IMAGE,
                        true));
        CustomerMenuView.StoreMenuItemView created = findItem(afterCreate, "Integration Bowl");
        assertEquals(OWN_IMAGE, created.imageUrl());
        assertTrue(created.isAvailable());

        CustomerMenuView afterUpdate = merchantMenuService.updateItem(
                1L, created.itemId(), new MenuItemUpdateRequest(null, null, "", new BigDecimal("21.50"), "", false));
        CustomerMenuView.StoreMenuItemView updated = findItem(afterUpdate, "Integration Bowl");
        assertNull(updated.description());
        assertNull(updated.imageUrl());
        assertEquals(0, new BigDecimal("21.50").compareTo(updated.price()));
        assertFalse(updated.isAvailable());

        ApiException conflict =
                assertThrows(ApiException.class, () -> merchantMenuService.deleteCategory(1L, category.categoryId()));
        assertEquals(HttpStatus.CONFLICT, conflict.status());

        CustomerMenuView afterDeleteItem = merchantMenuService.deleteItem(1L, created.itemId());
        assertTrue(afterDeleteItem.items().stream().noneMatch(item -> item.itemId() == created.itemId()));

        CustomerMenuView afterDeleteCategory = merchantMenuService.deleteCategory(1L, category.categoryId());
        assertTrue(afterDeleteCategory.categories().stream()
                .noneMatch(value -> value.categoryId() == category.categoryId()));
    }

    /** 当前门店菜品不得绑定其他门店受控前缀。 */
    @Test
    void rejectsForeignStoreImagePrefixWithoutInsertingItem() {
        CustomerMenuView afterCategory =
                merchantMenuService.createCategory(1L, new MenuCategoryCreateRequest("Foreign Image Case", null, 100));
        CustomerMenuView.MenuCategoryView category = afterCategory.categories().stream()
                .filter(value -> value.name().equals("Foreign Image Case"))
                .findFirst()
                .orElseThrow();

        ApiException exception = assertThrows(
                ApiException.class,
                () -> merchantMenuService.createItem(
                        1L,
                        new MenuItemCreateRequest(
                                category.categoryId(),
                                "Rejected Bowl",
                                null,
                                new BigDecimal("12.00"),
                                FOREIGN_IMAGE,
                                true)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        CustomerMenuView afterRejected = merchantMenuService.getMenu(1L);
        assertTrue(afterRejected.items().stream().noneMatch(item -> item.name().equals("Rejected Bowl")));
    }

    private static CustomerMenuView.StoreMenuItemView findItem(CustomerMenuView menu, String name) {
        return menu.items().stream()
                .filter(item -> item.name().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
