package com.quickbite.modules.delivery.internal;

import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.persistence.JdbcTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 顾客订单履约追踪只读查询仓储。
 */
@Repository
public class OrderTrackingRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public OrderTrackingRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 读取订单所有者、履约时间戳、取餐与收货位置以及评价资格。
     *
     * @param orderId 订单 ID
     * @return 订单存在时返回追踪记录
     */
    public Optional<OwnedTrackingRecord> findByOrderId(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT o.user_id,
                               o.order_id,
                               o.store_id,
                               o.status,
                               s.name AS store_name,
                               s.city AS store_city,
                               s.address AS store_address,
                               s.latitude AS store_latitude,
                               s.longitude AS store_longitude,
                               o.delivery_address,
                               o.delivery_latitude,
                               o.delivery_longitude,
                               d.assigned_at,
                               d.picked_up_at,
                               d.delivered_at,
                               EXISTS (
                                   SELECT 1
                                     FROM review r
                                    WHERE r.order_id = o.order_id
                               ) AS review_submitted
                          FROM orders o
                          JOIN store s ON s.store_id = o.store_id
                          LEFT JOIN delivery d ON d.order_id = o.order_id
                         WHERE o.order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> mapRecord(resultSet))
                .optional();
    }

    private static OwnedTrackingRecord mapRecord(ResultSet resultSet) throws SQLException {
        long orderId = resultSet.getLong("order_id");
        long storeId = resultSet.getLong("store_id");
        OrderStatus status = OrderStatus.valueOf(resultSet.getString("status"));
        Instant assignedAt = JdbcTime.instant(resultSet, "assigned_at");
        Instant pickedUpAt = JdbcTime.instant(resultSet, "picked_up_at");
        Instant deliveredAt = JdbcTime.instant(resultSet, "delivered_at");
        boolean reviewSubmitted = resultSet.getBoolean("review_submitted");
        TrackingSnapshotView snapshot = new TrackingSnapshotView(
                orderId,
                storeId,
                status,
                resultSet.getString("store_name"),
                resultSet.getString("store_city"),
                resultSet.getString("store_address"),
                resultSet.getBigDecimal("store_latitude"),
                resultSet.getBigDecimal("store_longitude"),
                resultSet.getString("delivery_address"),
                resultSet.getBigDecimal("delivery_latitude"),
                resultSet.getBigDecimal("delivery_longitude"),
                assignedAt,
                pickedUpAt,
                deliveredAt,
                status == OrderStatus.DELIVERED && !reviewSubmitted,
                reviewSubmitted);
        return new OwnedTrackingRecord(resultSet.getLong("user_id"), snapshot);
    }

    /**
     * 带订单所有者的追踪查询结果，仅在配送模块内部使用。
     *
     * @param ownerUserId 订单所属顾客用户 ID
     * @param snapshot 可返回给顾客的追踪快照
     */
    public record OwnedTrackingRecord(long ownerUserId, TrackingSnapshotView snapshot) {}
}
