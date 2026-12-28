package com.quickbite.modules.cart.internal;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 购物车表及关联菜品、门店状态的读写仓储。
 */
@Repository
public class CartRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public CartRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询门店名称与营业状态。
     *
     * @param storeId 门店 ID
     * @return 门店存在时返回状态
     */
    public Optional<StoreState> findStore(long storeId) {
        return jdbcClient
                .sql("SELECT name, is_open FROM store WHERE store_id = :storeId")
                .param("storeId", storeId)
                .query((resultSet, rowNumber) ->
                        new StoreState(resultSet.getString("name"), resultSet.getBoolean("is_open")))
                .optional();
    }

    /**
     * 查询当前顾客在指定门店的购物车行。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 按加入顺序排列的购物车行
     */
    public List<CartRow> listStoreRows(long userId, long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT ci.cart_item_id,
                               ci.item_id,
                               mi.category_id,
                               mi.name,
                               mi.description,
                               mi.price,
                               mi.image_url,
                               ci.quantity,
                               mi.is_available
                          FROM cart_item ci
                          JOIN menu_item mi ON mi.item_id = ci.item_id
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE ci.user_id = :userId
                           AND mc.store_id = :storeId
                         ORDER BY ci.created_at ASC, ci.cart_item_id ASC
                        """)
                .param("userId", userId)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> mapRow(resultSet))
                .list();
    }

    /**
     * 查询菜品归属门店、可售与营业状态。
     *
     * @param itemId 菜品 ID
     * @return 菜品存在时返回状态
     */
    public Optional<MenuItemState> findMenuItem(long itemId) {
        return jdbcClient
                .sql(
                        """
                        SELECT mi.item_id,
                               mc.store_id,
                               mi.is_available,
                               s.is_open
                          FROM menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                          JOIN store s ON s.store_id = mc.store_id
                         WHERE mi.item_id = :itemId
                        """)
                .param("itemId", itemId)
                .query((resultSet, rowNumber) -> new MenuItemState(
                        resultSet.getLong("item_id"),
                        resultSet.getLong("store_id"),
                        resultSet.getBoolean("is_available"),
                        resultSet.getBoolean("is_open")))
                .optional();
    }

    /**
     * 新增或覆盖当前顾客的指定菜品数量。
     *
     * @param userId 当前顾客用户 ID
     * @param itemId 菜品 ID
     * @param quantity 数量
     */
    public void upsertItem(long userId, long itemId, int quantity) {
        jdbcClient
                .sql(
                        """
                        INSERT INTO cart_item (
                            user_id, item_id, quantity, created_at, updated_at
                        )
                        VALUES (
                            :userId, :itemId, :quantity, NOW(), NOW()
                        )
                        ON DUPLICATE KEY UPDATE
                            quantity = :quantity,
                            updated_at = NOW()
                        """)
                .param("userId", userId)
                .param("itemId", itemId)
                .param("quantity", quantity)
                .update();
    }

    /**
     * 删除当前顾客购物车中的指定菜品。
     *
     * @param userId 当前顾客用户 ID
     * @param itemId 菜品 ID
     * @return 受影响行数
     */
    public int deleteItem(long userId, long itemId) {
        return jdbcClient
                .sql(
                        """
                        DELETE FROM cart_item
                         WHERE user_id = :userId
                           AND item_id = :itemId
                        """)
                .param("userId", userId)
                .param("itemId", itemId)
                .update();
    }

    /**
     * 删除当前顾客指定门店的全部购物车项。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 受影响行数
     */
    public int clearStoreItems(long userId, long storeId) {
        return jdbcClient
                .sql(
                        """
                        DELETE FROM cart_item
                         WHERE user_id = :userId
                           AND item_id IN (
                               SELECT mi.item_id
                                 FROM menu_item mi
                                 JOIN menu_category mc ON mc.category_id = mi.category_id
                                WHERE mc.store_id = :storeId
                           )
                        """)
                .param("userId", userId)
                .param("storeId", storeId)
                .update();
    }

    /**
     * 在锁单事务中锁定并返回指定门店的购物车行。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 已锁定购物车行
     */
    public List<CartRow> lockStoreRows(long userId, long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT ci.cart_item_id,
                               ci.item_id,
                               mi.category_id,
                               mi.name,
                               mi.description,
                               mi.price,
                               mi.image_url,
                               ci.quantity,
                               mi.is_available
                          FROM cart_item ci
                          JOIN menu_item mi ON mi.item_id = ci.item_id
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE ci.user_id = :userId
                           AND mc.store_id = :storeId
                         ORDER BY ci.cart_item_id ASC
                           FOR UPDATE
                        """)
                .param("userId", userId)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> mapRow(resultSet))
                .list();
    }

    /**
     * 删除锁单事务读取到的单条购物车行。
     *
     * @param userId 当前顾客用户 ID
     * @param cartItemId 购物车行 ID
     * @return 受影响行数
     */
    public int deleteLockedItem(long userId, long cartItemId) {
        return jdbcClient
                .sql(
                        """
                        DELETE FROM cart_item
                         WHERE user_id = :userId
                           AND cart_item_id = :cartItemId
                        """)
                .param("userId", userId)
                .param("cartItemId", cartItemId)
                .update();
    }

    private static CartRow mapRow(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new CartRow(
                resultSet.getLong("cart_item_id"),
                resultSet.getLong("item_id"),
                resultSet.getLong("category_id"),
                resultSet.getString("name"),
                resultSet.getString("description"),
                resultSet.getBigDecimal("price"),
                resultSet.getString("image_url"),
                resultSet.getInt("quantity"),
                resultSet.getBoolean("is_available"));
    }

    /**
     * 门店展示与营业状态。
     *
     * @param name 门店名称
     * @param isOpen 是否营业
     */
    record StoreState(String name, boolean isOpen) {}

    /**
     * 购物车行和菜品当前状态。
     *
     * @param cartItemId 购物车行 ID
     * @param itemId 菜品 ID
     * @param categoryId 分类 ID
     * @param name 菜品名称
     * @param description 菜品描述；可空
     * @param price 当前单价
     * @param imageUrl 图片路径；可空
     * @param quantity 数量
     * @param available 是否可售
     */
    record CartRow(
            long cartItemId,
            long itemId,
            long categoryId,
            String name,
            String description,
            BigDecimal price,
            String imageUrl,
            int quantity,
            boolean available) {}

    /**
     * 菜品当前销售约束。
     *
     * @param itemId 菜品 ID
     * @param storeId 所属门店 ID
     * @param available 是否可售
     * @param storeOpen 门店是否营业
     */
    record MenuItemState(long itemId, long storeId, boolean available, boolean storeOpen) {}
}
