package com.quickbite.modules.menu.internal;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 商家菜单分类与菜品表的归属模块写仓储。
 */
@Repository
class MerchantMenuRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    MerchantMenuRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * @param storeId 门店 ID
     * @param categoryId 分类 ID
     * @return 当前门店下的分类记录
     */
    Optional<CustomerMenuView.MenuCategoryView> findCategory(long storeId, long categoryId) {
        return jdbcClient
                .sql(
                        """
                        SELECT category_id, name, parent_id, sort_order
                          FROM menu_category
                         WHERE category_id = :categoryId
                           AND store_id = :storeId
                        """)
                .param("storeId", storeId)
                .param("categoryId", categoryId)
                .query((resultSet, rowNumber) -> new CustomerMenuView.MenuCategoryView(
                        resultSet.getLong("category_id"),
                        resultSet.getString("name"),
                        resultSet.getObject("parent_id", Long.class),
                        resultSet.getInt("sort_order")))
                .optional();
    }

    /**
     * @param storeId 门店 ID
     * @param categoryId 分类 ID
     * @return 是否仍有子分类
     */
    boolean hasChildCategories(long storeId, long categoryId) {
        return jdbcClient
                        .sql(
                                """
                        SELECT COUNT(*)
                          FROM menu_category
                         WHERE store_id = :storeId
                           AND parent_id = :categoryId
                        """)
                        .param("storeId", storeId)
                        .param("categoryId", categoryId)
                        .query(Integer.class)
                        .single()
                > 0;
    }

    /**
     * @param storeId 门店 ID
     * @param categoryId 分类 ID
     * @return 分类下是否仍有菜品
     */
    boolean hasItems(long storeId, long categoryId) {
        return jdbcClient
                        .sql(
                                """
                        SELECT COUNT(*)
                          FROM menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE mc.store_id = :storeId
                           AND mc.category_id = :categoryId
                        """)
                        .param("storeId", storeId)
                        .param("categoryId", categoryId)
                        .query(Integer.class)
                        .single()
                > 0;
    }

    /**
     * @param storeId 门店 ID
     * @param name 分类名称
     * @param parentId 父分类 ID；可空
     * @param sortOrder 展示顺序
     * @return 新分类快照
     */
    CustomerMenuView.MenuCategoryView createCategory(long storeId, String name, Long parentId, int sortOrder) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO menu_category (store_id, parent_id, name, sort_order)
                        VALUES (:storeId, :parentId, :name, :sortOrder)
                        """)
                .param("storeId", storeId)
                .param("parentId", parentId)
                .param("name", name)
                .param("sortOrder", sortOrder)
                .update(keyHolder, "category_id");
        if (inserted != 1) {
            throw new IllegalStateException("Menu category was not inserted.");
        }
        long categoryId = requireGeneratedId(keyHolder, "category_id");
        return new CustomerMenuView.MenuCategoryView(categoryId, name, parentId, sortOrder);
    }

    /**
     * @param storeId 门店 ID
     * @param categoryId 分类 ID
     * @param name 分类名称
     * @param sortOrder 展示顺序
     * @return 受影响行数
     */
    int updateCategory(long storeId, long categoryId, String name, int sortOrder) {
        return jdbcClient
                .sql(
                        """
                        UPDATE menu_category
                           SET name = :name,
                               sort_order = :sortOrder
                         WHERE category_id = :categoryId
                           AND store_id = :storeId
                        """)
                .param("storeId", storeId)
                .param("categoryId", categoryId)
                .param("name", name)
                .param("sortOrder", sortOrder)
                .update();
    }

    /**
     * @param storeId 门店 ID
     * @param categoryId 分类 ID
     * @return 受影响行数
     */
    int deleteCategory(long storeId, long categoryId) {
        return jdbcClient
                .sql(
                        """
                        DELETE FROM menu_category
                         WHERE category_id = :categoryId
                           AND store_id = :storeId
                        """)
                .param("storeId", storeId)
                .param("categoryId", categoryId)
                .update();
    }

    /**
     * @param storeId 门店 ID
     * @param itemId 菜品 ID
     * @return 当前门店下的菜品快照
     */
    Optional<CustomerMenuView.StoreMenuItemView> findItem(long storeId, long itemId) {
        return jdbcClient
                .sql(
                        """
                        SELECT mi.item_id,
                               mi.category_id,
                               mi.name,
                               mi.description,
                               mi.price,
                               mi.image_url,
                               mi.is_available
                          FROM menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE mi.item_id = :itemId
                           AND mc.store_id = :storeId
                        """)
                .param("storeId", storeId)
                .param("itemId", itemId)
                .query((resultSet, rowNumber) -> new CustomerMenuView.StoreMenuItemView(
                        resultSet.getLong("item_id"),
                        resultSet.getLong("category_id"),
                        resultSet.getString("name"),
                        resultSet.getString("description"),
                        resultSet.getBigDecimal("price"),
                        resultSet.getString("image_url"),
                        resultSet.getBoolean("is_available")))
                .optional();
    }

    /**
     * @param categoryId 已校验归属门店的分类 ID
     * @param name 菜品名称
     * @param description 菜品描述；可空
     * @param price 售价
     * @param imageUrl 图片路径；可空
     * @param isAvailable 是否可售
     * @return 新菜品快照
     */
    CustomerMenuView.StoreMenuItemView createItem(
            long categoryId, String name, String description, BigDecimal price, String imageUrl, boolean isAvailable) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO menu_item (
                            category_id, name, description, price, image_url,
                            is_available, created_at, updated_at
                        )
                        VALUES (
                            :categoryId, :name, :description, :price, :imageUrl,
                            :isAvailable, NOW(), NOW()
                        )
                        """)
                .param("categoryId", categoryId)
                .param("name", name)
                .param("description", description)
                .param("price", price)
                .param("imageUrl", imageUrl)
                .param("isAvailable", isAvailable ? 1 : 0)
                .update(keyHolder, "item_id");
        if (inserted != 1) {
            throw new IllegalStateException("Menu item was not inserted.");
        }
        long itemId = requireGeneratedId(keyHolder, "item_id");
        return new CustomerMenuView.StoreMenuItemView(
                itemId, categoryId, name, description, price, imageUrl, isAvailable);
    }

    /**
     * @param storeId 门店 ID
     * @param itemId 菜品 ID
     * @param categoryId 新分类 ID
     * @param name 新名称
     * @param description 新描述；可空
     * @param price 新售价
     * @param imageUrl 新图片路径；可空
     * @param isAvailable 新可售状态
     * @return 受影响行数
     */
    int updateItem(
            long storeId,
            long itemId,
            long categoryId,
            String name,
            String description,
            BigDecimal price,
            String imageUrl,
            boolean isAvailable) {
        return jdbcClient
                .sql(
                        """
                        UPDATE menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                           SET mi.category_id = :categoryId,
                               mi.name = :name,
                               mi.description = :description,
                               mi.price = :price,
                               mi.image_url = :imageUrl,
                               mi.is_available = :isAvailable,
                               mi.updated_at = NOW()
                         WHERE mi.item_id = :itemId
                           AND mc.store_id = :storeId
                        """)
                .param("storeId", storeId)
                .param("itemId", itemId)
                .param("categoryId", categoryId)
                .param("name", name)
                .param("description", description)
                .param("price", price)
                .param("imageUrl", imageUrl)
                .param("isAvailable", isAvailable ? 1 : 0)
                .update();
    }

    /**
     * @param storeId 门店 ID
     * @param itemId 菜品 ID
     * @return 受影响行数
     */
    int deleteItem(long storeId, long itemId) {
        return jdbcClient
                .sql(
                        """
                        DELETE mi
                          FROM menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE mi.item_id = :itemId
                           AND mc.store_id = :storeId
                        """)
                .param("storeId", storeId)
                .param("itemId", itemId)
                .update();
    }

    private static long requireGeneratedId(KeyHolder keyHolder, String columnName) {
        Number generated = Objects.requireNonNull(keyHolder.getKey(), columnName + " was not generated.");
        return generated.longValue();
    }
}
