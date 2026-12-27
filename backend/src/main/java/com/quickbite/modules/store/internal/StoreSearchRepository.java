package com.quickbite.modules.store.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 顾客搜店搜菜与门店摘要只读查询仓储。
 */
@Repository
public class StoreSearchRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public StoreSearchRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 按城市与关键词查询门店；关键词可匹配门店、菜系或任一在售菜品。
     *
     * @param city 规范化后的城市；未指定时为 {@code null}
     * @param keyword 规范化后的关键词；未指定时为 {@code null}
     * @return 营业门店优先的门店结果
     */
    public List<StoreRow> searchStores(String city, String keyword) {
        StringBuilder sql = new StringBuilder(
                """
                SELECT s.store_id,
                       s.name,
                       s.cuisine_type,
                       s.description,
                       s.logo_url,
                       s.city,
                       s.address,
                       s.phone,
                       s.opening_hours,
                       s.is_open
                  FROM store s
                 WHERE 1 = 1
                """);
        if (city != null) {
            sql.append(" AND LOWER(s.city) = LOWER(:city)");
        }
        if (keyword != null) {
            sql.append(
                    """
                     AND (
                         LOWER(s.name) LIKE LOWER(:pattern)
                         OR LOWER(COALESCE(s.cuisine_type, '')) LIKE LOWER(:pattern)
                         OR EXISTS (
                             SELECT 1
                               FROM menu_item mi
                               JOIN menu_category mc ON mc.category_id = mi.category_id
                              WHERE mc.store_id = s.store_id
                                AND mi.is_available = 1
                                AND LOWER(mi.name) LIKE LOWER(:pattern)
                         )
                     )
                    """);
        }
        sql.append(" ORDER BY s.is_open DESC, s.store_id ASC");

        var spec = jdbcClient.sql(sql.toString());
        if (city != null) {
            spec = spec.param("city", city);
        }
        if (keyword != null) {
            spec = spec.param("pattern", likePattern(keyword));
        }
        return spec.query((resultSet, rowNumber) -> new StoreRow(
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
                .list();
    }

    /**
     * 查询关键词命中的在售菜品，并按门店分组。
     *
     * @param city 规范化后的城市；未指定时为 {@code null}
     * @param keyword 规范化后的关键词；未指定时返回空映射
     * @return 门店 ID 到命中菜品的稳定顺序映射
     */
    public Map<Long, List<StoreSearchDishView>> findMatchingDishes(String city, String keyword) {
        if (keyword == null) {
            return Map.of();
        }

        StringBuilder sql = new StringBuilder(
                """
                SELECT mc.store_id,
                       mi.item_id,
                       mi.name,
                       mi.price,
                       mi.image_url
                  FROM menu_item mi
                  JOIN menu_category mc ON mc.category_id = mi.category_id
                  JOIN store s ON s.store_id = mc.store_id
                 WHERE mi.is_available = 1
                   AND LOWER(mi.name) LIKE LOWER(:pattern)
                """);
        if (city != null) {
            sql.append(" AND LOWER(s.city) = LOWER(:city)");
        }
        sql.append(" ORDER BY mc.store_id ASC, mi.item_id ASC");

        var spec = jdbcClient.sql(sql.toString()).param("pattern", likePattern(keyword));
        if (city != null) {
            spec = spec.param("city", city);
        }

        Map<Long, List<StoreSearchDishView>> dishesByStore = new LinkedHashMap<>();
        spec.query((resultSet, rowNumber) -> {
                    long storeId = resultSet.getLong("store_id");
                    dishesByStore
                            .computeIfAbsent(storeId, ignored -> new ArrayList<>())
                            .add(new StoreSearchDishView(
                                    resultSet.getLong("item_id"),
                                    resultSet.getString("name"),
                                    resultSet.getBigDecimal("price"),
                                    resultSet.getString("image_url")));
                    return null;
                })
                .list();
        return dishesByStore;
    }

    private static String likePattern(String keyword) {
        String escaped = keyword.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /**
     * 门店搜索结果行。
     *
     * @param storeId 门店 ID
     * @param name 门店名称
     * @param cuisineType 菜系；可空
     * @param description 门店简介；可空
     * @param logoUrl 门店图片路径；可空
     * @param city 所在城市
     * @param address 街道地址
     * @param phone 联系电话
     * @param openingHours 营业时间
     * @param isOpen 是否营业
     */
    record StoreRow(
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
