package com.quickbite.modules.analytics.internal;

import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.persistence.JdbcTime;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 商家经营数据看板的只读原生 SQL 仓储，全部查询限定单一门店。
 */
@Repository
class MerchantAnalyticsRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    MerchantAnalyticsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 单表查询门店已付款订单汇总及数据库当前业务日期。
     *
     * @param storeId 门店 ID
     * @return 汇总指标与业务日期
     */
    SalesQueryResult findSalesSummary(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT COUNT(*) AS paid_order_count,
                               COALESCE(SUM(o.total_amount), 0) AS revenue,
                               ROUND(AVG(o.total_amount), 2) AS average_order_value,
                               CURRENT_DATE AS as_of_date
                          FROM orders o
                         WHERE o.store_id = :storeId
                           AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                        """)
                .param("storeId", storeId)
                .query((rs, rowNum) -> new SalesQueryResult(
                        new MerchantAnalyticsSnapshotView.SalesSummary(
                                rs.getLong("paid_order_count"),
                                rs.getBigDecimal("revenue"),
                                rs.getBigDecimal("average_order_value")),
                        rs.getDate("as_of_date").toLocalDate()))
                .single();
    }

    /**
     * 内连接查询本店顾客消费排行。
     *
     * @param storeId 门店 ID
     * @return 按营收降序的顾客消费行
     */
    List<MerchantAnalyticsSnapshotView.CustomerSalesRow> findCustomerSales(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT u.user_id, u.full_name,
                               COUNT(*) AS order_count,
                               SUM(o.total_amount) AS revenue
                          FROM orders o
                          INNER JOIN app_user u ON u.user_id = o.user_id
                         WHERE o.store_id = :storeId
                           AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                         GROUP BY u.user_id, u.full_name
                         ORDER BY revenue DESC, u.user_id
                         LIMIT 10
                        """)
                .param("storeId", storeId)
                .query((rs, rowNum) -> new MerchantAnalyticsSnapshotView.CustomerSalesRow(
                        rs.getLong("user_id"),
                        rs.getString("full_name"),
                        rs.getLong("order_count"),
                        rs.getBigDecimal("revenue")))
                .list();
    }

    /**
     * 左外连接查询本店当前菜单中无有效付款销量的菜品。
     *
     * @param storeId 门店 ID
     * @return 滞销菜品列表
     */
    List<MerchantAnalyticsSnapshotView.UnsoldItemRow> findUnsoldItems(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT mi.item_id, mi.name, mc.category_id, mc.name AS category_name
                          FROM menu_category mc
                          JOIN menu_item mi ON mi.category_id = mc.category_id
                          LEFT JOIN (
                              order_item oi
                              JOIN orders o
                                ON o.order_id = oi.order_id
                               AND o.store_id = :storeId
                               AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                          ) ON oi.item_id = mi.item_id
                         WHERE mc.store_id = :storeId
                         GROUP BY mi.item_id, mi.name, mc.category_id, mc.name
                        HAVING COUNT(oi.order_item_id) = 0
                         ORDER BY mi.item_id
                         LIMIT 50
                        """)
                .param("storeId", storeId)
                .query((rs, rowNum) -> new MerchantAnalyticsSnapshotView.UnsoldItemRow(
                        rs.getLong("item_id"),
                        rs.getString("name"),
                        rs.getLong("category_id"),
                        rs.getString("category_name")))
                .list();
    }

    /**
     * 自连接查询本店分类与父分类名称。
     *
     * @param storeId 门店 ID
     * @return 分类层级行
     */
    List<MerchantAnalyticsSnapshotView.CategoryHierarchyRow> findCategoryHierarchy(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT c.category_id, c.name AS category_name, c.parent_id, p.name AS parent_name
                          FROM menu_category c
                          LEFT JOIN menu_category p
                                 ON p.category_id = c.parent_id
                                AND p.store_id = c.store_id
                         WHERE c.store_id = :storeId
                         ORDER BY c.sort_order, c.category_id
                         LIMIT 50
                        """)
                .param("storeId", storeId)
                .query((rs, rowNum) -> new MerchantAnalyticsSnapshotView.CategoryHierarchyRow(
                        rs.getLong("category_id"),
                        rs.getString("category_name"),
                        rs.getObject("parent_id", Long.class),
                        rs.getString("parent_name")))
                .list();
    }

    /**
     * 按成交明细聚合分组查询菜品销量与营收排行。
     *
     * @param storeId 门店 ID
     * @return 菜品营收排行行
     */
    List<MerchantAnalyticsSnapshotView.ItemRevenueRow> findItemRevenue(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT oi.item_id, oi.item_name,
                               SUM(oi.quantity) AS units_sold,
                               SUM(oi.quantity * oi.unit_price) AS revenue
                          FROM orders o
                          JOIN order_item oi ON oi.order_id = o.order_id
                         WHERE o.store_id = :storeId
                           AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                         GROUP BY oi.item_id, oi.item_name
                         ORDER BY revenue DESC, units_sold DESC, oi.item_name
                         LIMIT 10
                        """)
                .param("storeId", storeId)
                .query((rs, rowNum) -> new MerchantAnalyticsSnapshotView.ItemRevenueRow(
                        rs.getObject("item_id", Long.class),
                        rs.getString("item_name"),
                        rs.getLong("units_sold"),
                        rs.getBigDecimal("revenue")))
                .list();
    }

    /**
     * 按付款日期查询近 30 个自然日有单的日期汇总。
     *
     * @param storeId 门店 ID
     * @return 非零日期的趋势点列表
     */
    List<MerchantAnalyticsSnapshotView.DailyTrendPoint> findDailySalesTrend(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT DATE(o.paid_at) AS metric_date,
                               COUNT(*) AS order_count,
                               SUM(o.total_amount) AS revenue
                          FROM orders o
                         WHERE o.store_id = :storeId
                           AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                           AND o.paid_at >= DATE_SUB(CURDATE(), INTERVAL 29 DAY)
                           AND o.paid_at < DATE_ADD(CURDATE(), INTERVAL 1 DAY)
                         GROUP BY DATE(o.paid_at)
                         ORDER BY metric_date
                        """)
                .param("storeId", storeId)
                .query((rs, rowNum) -> new MerchantAnalyticsSnapshotView.DailyTrendPoint(
                        rs.getDate("metric_date").toLocalDate(),
                        rs.getLong("order_count"),
                        rs.getBigDecimal("revenue")))
                .list();
    }

    /**
     * 查询近 30 天送达订单的完成单数与平均配送分钟数。
     *
     * @param storeId 门店 ID
     * @return 完成配送单数与可空平均分钟数
     */
    DeliveryAverage findDeliveryAverage(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT COUNT(*) AS completed_delivery_count,
                               ROUND(AVG(
                                   TIMESTAMPDIFF(SECOND, d.picked_up_at, d.delivered_at) / 60.0
                               ), 1) AS average_delivery_minutes
                          FROM orders o
                          JOIN delivery d ON d.order_id = o.order_id
                         WHERE o.store_id = :storeId
                           AND o.status = 'DELIVERED'
                           AND d.picked_up_at IS NOT NULL
                           AND d.delivered_at IS NOT NULL
                           AND d.delivered_at >= DATE_SUB(CURDATE(), INTERVAL 29 DAY)
                           AND d.delivered_at < DATE_ADD(CURDATE(), INTERVAL 1 DAY)
                        """)
                .param("storeId", storeId)
                .query((rs, rowNum) -> new DeliveryAverage(
                        rs.getLong("completed_delivery_count"), rs.getBigDecimal("average_delivery_minutes")))
                .single();
    }

    /**
     * 非相关标量子查询查询高于本店平均售价的菜品。
     *
     * @param storeId 门店 ID
     * @return 高于本店均价的菜品列表
     */
    List<MerchantAnalyticsSnapshotView.PricedItemRow> findAboveStoreAverageItems(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT mi.item_id, mi.name, mc.name AS category_name, mi.price
                          FROM menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE mc.store_id = :storeId
                           AND mi.price > (
                               SELECT AVG(mi2.price)
                                 FROM menu_item mi2
                                 JOIN menu_category mc2 ON mc2.category_id = mi2.category_id
                                WHERE mc2.store_id = :storeId
                           )
                         ORDER BY mi.price DESC, mi.item_id
                         LIMIT 50
                        """)
                .param("storeId", storeId)
                .query(MerchantAnalyticsRepository::mapPricedItem)
                .list();
    }

    /**
     * 相关子查询查询高于所属分类平均售价的菜品。
     *
     * @param storeId 门店 ID
     * @return 分类溢价菜品列表
     */
    List<MerchantAnalyticsSnapshotView.PricedItemRow> findCategoryPremiumItems(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT mi.item_id, mi.name, mc.name AS category_name, mi.price
                          FROM menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE mc.store_id = :storeId
                           AND mi.price > (
                               SELECT AVG(mi2.price)
                                 FROM menu_item mi2
                                WHERE mi2.category_id = mi.category_id
                           )
                         ORDER BY mc.category_id, mi.price DESC, mi.item_id
                         LIMIT 50
                        """)
                .param("storeId", storeId)
                .query(MerchantAnalyticsRepository::mapPricedItem)
                .list();
    }

    /**
     * 集合运算并集：本店下单或评价顾客去重名单。
     *
     * @param storeId 门店 ID
     * @return 并集顾客名单
     */
    List<MerchantAnalyticsSnapshotView.CustomerIdentityRow> findOrderedOrReviewedCustomers(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT u.user_id, u.full_name
                          FROM (
                              SELECT o.user_id
                                FROM orders o
                               WHERE o.store_id = :storeId
                                 AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                               UNION
                              SELECT o.user_id
                                FROM orders o
                                JOIN review r ON r.order_id = o.order_id
                               WHERE o.store_id = :storeId
                                 AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                          ) AS audience
                          JOIN app_user u ON u.user_id = audience.user_id
                         ORDER BY u.full_name, u.user_id
                         LIMIT 50
                        """)
                .param("storeId", storeId)
                .query(MerchantAnalyticsRepository::mapCustomerIdentity)
                .list();
    }

    /**
     * 集合运算交集：本店既下单又写过评价的顾客名单。
     *
     * @param storeId 门店 ID
     * @return 交集顾客名单
     */
    List<MerchantAnalyticsSnapshotView.CustomerIdentityRow> findOrderedAndReviewedCustomers(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT u.user_id, u.full_name
                          FROM (
                              SELECT o.user_id
                                FROM orders o
                               WHERE o.store_id = :storeId
                                 AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                              INTERSECT
                              SELECT o.user_id
                                FROM orders o
                                JOIN review r ON r.order_id = o.order_id
                               WHERE o.store_id = :storeId
                                 AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                          ) AS audience
                          JOIN app_user u ON u.user_id = audience.user_id
                         ORDER BY u.full_name, u.user_id
                         LIMIT 50
                        """)
                .param("storeId", storeId)
                .query(MerchantAnalyticsRepository::mapCustomerIdentity)
                .list();
    }

    /**
     * 集合运算差集：本店已付款下单但未写评价的顾客名单。
     *
     * @param storeId 门店 ID
     * @return 差集顾客名单
     */
    List<MerchantAnalyticsSnapshotView.CustomerIdentityRow> findOrderedNotReviewedCustomers(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT u.user_id, u.full_name
                          FROM (
                              SELECT o.user_id
                                FROM orders o
                               WHERE o.store_id = :storeId
                                 AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                               EXCEPT
                              SELECT o.user_id
                                FROM orders o
                                JOIN review r ON r.order_id = o.order_id
                               WHERE o.store_id = :storeId
                                 AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                          ) AS audience
                          JOIN app_user u ON u.user_id = audience.user_id
                         ORDER BY u.full_name, u.user_id
                         LIMIT 50
                        """)
                .param("storeId", storeId)
                .query(MerchantAnalyticsRepository::mapCustomerIdentity)
                .list();
    }

    /**
     * 多表连接查询本店最近已付款订单的履约概览。
     *
     * @param storeId 门店 ID
     * @return 履约概览行列表
     */
    List<MerchantAnalyticsSnapshotView.FulfillmentOrderRow> findFulfillmentOrders(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT o.order_id, s.name AS store_name,
                               u.full_name AS customer_name,
                               o.status, o.total_amount, o.payment_method,
                               cu.full_name AS courier_name,
                               d.picked_up_at, d.delivered_at, r.rating
                          FROM orders o
                          JOIN store s ON s.store_id = o.store_id
                          JOIN app_user u ON u.user_id = o.user_id
                          LEFT JOIN delivery d ON d.order_id = o.order_id
                          LEFT JOIN courier c ON c.user_id = d.courier_id
                          LEFT JOIN app_user cu ON cu.user_id = c.user_id
                          LEFT JOIN review r ON r.order_id = o.order_id
                         WHERE o.store_id = :storeId
                           AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                         ORDER BY o.created_at DESC, o.order_id DESC
                         LIMIT 10
                        """)
                .param("storeId", storeId)
                .query((rs, rowNum) -> new MerchantAnalyticsSnapshotView.FulfillmentOrderRow(
                        rs.getLong("order_id"),
                        rs.getString("store_name"),
                        rs.getString("customer_name"),
                        OrderStatus.valueOf(rs.getString("status")),
                        rs.getBigDecimal("total_amount"),
                        rs.getString("payment_method"),
                        rs.getString("courier_name"),
                        JdbcTime.instant(rs, "picked_up_at"),
                        JdbcTime.instant(rs, "delivered_at"),
                        rs.getObject("rating", Integer.class)))
                .list();
    }

    /**
     * 关系除法查询买遍本店全部非空分类的全满贯顾客。
     *
     * @param storeId 门店 ID
     * @return 全满贯顾客名单
     */
    List<MerchantAnalyticsSnapshotView.CustomerIdentityRow> findFullCoverageCustomers(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT u.user_id, u.full_name
                          FROM app_user u
                         WHERE EXISTS (
                               SELECT 1
                                 FROM orders o0
                                WHERE o0.user_id = u.user_id
                                  AND o0.store_id = :storeId
                                  AND o0.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                           )
                           AND EXISTS (
                               SELECT 1
                                 FROM menu_category mc0
                                WHERE mc0.store_id = :storeId
                                  AND EXISTS (
                                      SELECT 1
                                        FROM menu_item mi0
                                       WHERE mi0.category_id = mc0.category_id
                                  )
                           )
                           AND NOT EXISTS (
                               SELECT 1
                                 FROM menu_category mc
                                WHERE mc.store_id = :storeId
                                  AND EXISTS (
                                      SELECT 1
                                        FROM menu_item required_item
                                       WHERE required_item.category_id = mc.category_id
                                  )
                                  AND NOT EXISTS (
                                      SELECT 1
                                        FROM orders o
                                        JOIN order_item oi ON oi.order_id = o.order_id
                                        JOIN menu_item mi ON mi.item_id = oi.item_id
                                       WHERE o.user_id = u.user_id
                                         AND o.store_id = :storeId
                                         AND o.status IN ('PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED')
                                         AND mi.category_id = mc.category_id
                                  )
                           )
                         ORDER BY u.full_name, u.user_id
                         LIMIT 50
                        """)
                .param("storeId", storeId)
                .query(MerchantAnalyticsRepository::mapCustomerIdentity)
                .list();
    }

    private static MerchantAnalyticsSnapshotView.PricedItemRow mapPricedItem(ResultSet rs, int rowNum)
            throws SQLException {
        return new MerchantAnalyticsSnapshotView.PricedItemRow(
                rs.getLong("item_id"), rs.getString("name"), rs.getString("category_name"), rs.getBigDecimal("price"));
    }

    private static MerchantAnalyticsSnapshotView.CustomerIdentityRow mapCustomerIdentity(ResultSet rs, int rowNum)
            throws SQLException {
        return new MerchantAnalyticsSnapshotView.CustomerIdentityRow(rs.getLong("user_id"), rs.getString("full_name"));
    }

    /**
     * 单表汇总与数据库业务日期的组合查询结果。
     *
     * @param summary 汇总指标
     * @param asOfDate 数据库当前业务日期
     */
    record SalesQueryResult(MerchantAnalyticsSnapshotView.SalesSummary summary, LocalDate asOfDate) {}

    /**
     * 配送平均值查询结果。
     *
     * @param completedDeliveryCount 近 30 天完成送达单数
     * @param averageDeliveryMinutes 平均配送分钟数；无样本时为 {@code null}
     */
    record DeliveryAverage(long completedDeliveryCount, BigDecimal averageDeliveryMinutes) {}
}
