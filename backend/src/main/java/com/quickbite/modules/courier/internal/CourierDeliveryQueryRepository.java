package com.quickbite.modules.courier.internal;

import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.persistence.JdbcTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 骑手工作台所需的只读聚合查询仓储。
 *
 * <p>本仓储只执行 {@code SELECT}，配送与订单写操作分别由配送模块和订单模块的公开端口负责。
 */
@Repository
public class CourierDeliveryQueryRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public CourierDeliveryQueryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 统计骑手尚未送达的配送单数量。
     *
     * @param courierId 骑手用户 ID
     * @return 在途配送单数量
     */
    public long countActiveDeliveries(long courierId) {
        return jdbcClient
                .sql(
                        """
                        SELECT COUNT(*)
                          FROM delivery
                         WHERE courier_id = :courierId
                           AND delivered_at IS NULL
                        """)
                .param("courierId", courierId)
                .query(Long.class)
                .single();
    }

    /**
     * 查询待抢配送池快照，不返回顾客姓名、电话和订单备注。
     *
     * @return 按进入待抢池时间升序排列的配送池列表
     */
    public List<DeliveryPoolItemView> listDeliveryPool() {
        return jdbcClient
                .sql(
                        """
                        SELECT d.order_id,
                               o.store_id,
                               s.name AS store_name,
                               s.address AS store_address,
                               o.delivery_address,
                               o.total_amount,
                               d.created_at
                          FROM delivery d
                          JOIN orders o ON o.order_id = d.order_id
                          JOIN store s ON s.store_id = o.store_id
                         WHERE d.courier_id IS NULL
                           AND o.status = 'READY'
                         ORDER BY d.created_at, d.order_id
                        """)
                .query((resultSet, rowNumber) -> new DeliveryPoolItemView(
                        resultSet.getLong("order_id"),
                        resultSet.getLong("store_id"),
                        resultSet.getString("store_name"),
                        resultSet.getString("store_address"),
                        resultSet.getString("delivery_address"),
                        resultSet.getBigDecimal("total_amount"),
                        JdbcTime.instant(resultSet, "created_at")))
                .list();
    }

    /**
     * 查询骑手已分配及已完成订单。
     *
     * @param courierId 骑手用户 ID
     * @return 在途单优先、抢单时间倒序的骑手订单列表
     */
    public List<CourierOrderView> listOrders(long courierId) {
        return jdbcClient
                .sql(
                        """
                        SELECT o.order_id,
                               o.store_id,
                               s.name AS store_name,
                               s.address AS store_address,
                               o.delivery_address,
                               o.remark,
                               o.status,
                               o.total_amount,
                               d.assigned_at,
                               d.picked_up_at,
                               d.delivered_at,
                               d.updated_at
                          FROM delivery d
                          JOIN orders o ON o.order_id = d.order_id
                          JOIN store s ON s.store_id = o.store_id
                         WHERE d.courier_id = :courierId
                         ORDER BY CASE WHEN d.delivered_at IS NULL THEN 0 ELSE 1 END,
                                  d.assigned_at DESC,
                                  o.order_id DESC
                        """)
                .param("courierId", courierId)
                .query((resultSet, rowNumber) -> new CourierOrderView(
                        resultSet.getLong("order_id"),
                        resultSet.getLong("store_id"),
                        resultSet.getString("store_name"),
                        resultSet.getString("store_address"),
                        resultSet.getString("delivery_address"),
                        resultSet.getString("remark"),
                        OrderStatus.valueOf(resultSet.getString("status")),
                        resultSet.getBigDecimal("total_amount"),
                        JdbcTime.instant(resultSet, "assigned_at"),
                        JdbcTime.instant(resultSet, "picked_up_at"),
                        JdbcTime.instant(resultSet, "delivered_at"),
                        JdbcTime.instant(resultSet, "updated_at")))
                .list();
    }

    /**
     * 读取订单所属门店 ID，用于发布状态变化事件。
     *
     * @param orderId 订单 ID
     * @return 订单存在时返回门店 ID
     */
    public Optional<Long> findOrderStoreId(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT store_id
                          FROM orders
                         WHERE order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query(Long.class)
                .optional();
    }
}
