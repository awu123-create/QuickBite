package com.quickbite.modules.menu.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 顾客门店菜单只读查询仓储。
 */
@Repository
public class CustomerMenuRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public CustomerMenuRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询门店基础信息。
     *
     * @param storeId 门店 ID
     * @return 门店存在时返回基础记录
     */
    public Optional<StoreHeader> findStore(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT store_id,
                               name,
                               cuisine_type,
                               description,
                               logo_url,
                               city,
                               address,
                               phone,
                               opening_hours,
                               is_open
                          FROM store
                         WHERE store_id = :storeId
                        """)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> new StoreHeader(
                        resultSet.getLong("store_id"),
                        resultSet.getString("name"),
                        resultSet.getString("cuisine_type"),
                        resultSet.getString("description"),
                        resultSet.getString("logo_url"),
                        resultSet.getString("city"),
                        resultSet.getString("address"),
                        resultSet.getString("phone"),
                        resultSet.getString("opening_hours"),
                        resultSet.getBoolean("is_open")))
                .optional();
    }

    /**
     * 查询门店分类，按父分类与展示顺序排序。
     *
     * @param storeId 门店 ID
     * @return 分类列表
     */
    public List<CustomerMenuView.MenuCategoryView> listCategories(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT category_id, name, parent_id, sort_order
                          FROM menu_category
                         WHERE store_id = :storeId
                         ORDER BY parent_id IS NOT NULL,
                                  COALESCE(parent_id, category_id),
                                  sort_order,
                                  category_id
                        """)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> new CustomerMenuView.MenuCategoryView(
                        resultSet.getLong("category_id"),
                        resultSet.getString("name"),
                        resultSet.getObject("parent_id", Long.class),
                        resultSet.getInt("sort_order")))
                .list();
    }

    /**
     * 查询门店全部菜品及上下架状态。
     *
     * @param storeId 门店 ID
     * @return 菜品列表
     */
    public List<CustomerMenuView.StoreMenuItemView> listItems(long storeId) {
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
                         WHERE mc.store_id = :storeId
                         ORDER BY mc.sort_order, mc.category_id, mi.name, mi.item_id
                        """)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> new CustomerMenuView.StoreMenuItemView(
                        resultSet.getLong("item_id"),
                        resultSet.getLong("category_id"),
                        resultSet.getString("name"),
                        resultSet.getString("description"),
                        resultSet.getBigDecimal("price"),
                        resultSet.getString("image_url"),
                        resultSet.getBoolean("is_available")))
                .list();
    }

    /**
     * 门店菜单头部查询记录。
     *
     * @param storeId 门店 ID
     * @param name 门店名称
     * @param cuisineType 菜系；可空
     * @param description 简介；可空
     * @param logoUrl 图片路径；可空
     * @param city 城市
     * @param address 街道地址
     * @param phone 联系电话
     * @param openingHours 营业时间
     * @param isOpen 是否营业
     */
    record StoreHeader(
            long storeId,
            String name,
            String cuisineType,
            String description,
            String logoUrl,
            String city,
            String address,
            String phone,
            String openingHours,
            boolean isOpen) {}
}
