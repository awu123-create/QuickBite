package com.quickbite.modules.delivery.internal;

import com.quickbite.modules.delivery.DeliveryFulfillment;
import com.quickbite.modules.delivery.DeliveryState;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.persistence.JdbcTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 配送运行时对象 {@link Delivery} 与 MySQL {@code delivery} 表的持久化映射。
 */
@Repository
public class DeliveryRepository implements DeliveryFulfillment {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public DeliveryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * @param orderId 订单 ID
     * @return 对应配送任务
     */
    public Optional<Delivery> findById(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT order_id, courier_id, assigned_at, picked_up_at,
                               delivered_at, created_at, updated_at
                          FROM delivery
                         WHERE order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> mapDelivery(resultSet))
                .optional();
    }

    /** {@inheritDoc} */
    @Override
    public Optional<DeliveryState> findDeliveryState(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT o.order_id,
                               o.status,
                               d.courier_id,
                               d.assigned_at,
                               d.picked_up_at,
                               d.delivered_at,
                               d.updated_at
                          FROM orders o
                          JOIN delivery d ON d.order_id = o.order_id
                         WHERE o.order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> new DeliveryState(
                        resultSet.getLong("order_id"),
                        OrderStatus.valueOf(resultSet.getString("status")),
                        resultSet.getObject("courier_id", Long.class),
                        JdbcTime.instant(resultSet, "assigned_at"),
                        JdbcTime.instant(resultSet, "picked_up_at"),
                        JdbcTime.instant(resultSet, "delivered_at"),
                        JdbcTime.instant(resultSet, "updated_at")))
                .optional();
    }

    /** {@inheritDoc} */
    @Override
    public boolean deliveryExists(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT EXISTS (
                            SELECT 1
                              FROM delivery
                             WHERE order_id = :orderId
                        )
                        """)
                .param("orderId", orderId)
                .query(Boolean.class)
                .single();
    }

    /**
     * @return 尚无骑手领取的待抢配送任务
     */
    public List<Delivery> findUnclaimed() {
        return jdbcClient
                .sql(
                        """
                        SELECT order_id, courier_id, assigned_at, picked_up_at,
                               delivered_at, created_at, updated_at
                          FROM delivery
                         WHERE courier_id IS NULL
                         ORDER BY created_at, order_id
                        """)
                .query((resultSet, rowNumber) -> mapDelivery(resultSet))
                .list();
    }

    /**
     * @param courierId 骑手用户 ID
     * @return 该骑手尚未送达的配送任务
     */
    public List<Delivery> findActiveByCourier(long courierId) {
        return jdbcClient
                .sql(
                        """
                        SELECT order_id, courier_id, assigned_at, picked_up_at,
                               delivered_at, created_at, updated_at
                          FROM delivery
                         WHERE courier_id = :courierId
                           AND delivered_at IS NULL
                         ORDER BY assigned_at DESC, order_id DESC
                        """)
                .param("courierId", courierId)
                .query((resultSet, rowNumber) -> mapDelivery(resultSet))
                .list();
    }

    /**
     * 为订单创建待抢配送任务。
     *
     * @param orderId 订单 ID
     * @return 新建的配送运行时对象
     */
    public Delivery create(long orderId) {
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO delivery (order_id, created_at, updated_at)
                        VALUES (:orderId, NOW(), NOW())
                        """)
                .param("orderId", orderId)
                .update();
        if (inserted != 1) {
            throw new IllegalStateException("Delivery row was not inserted.");
        }
        return findById(orderId).orElseThrow(() -> new IllegalStateException("Inserted delivery row was not found."));
    }

    /**
     * 以条件更新原子领取尚未分配的配送任务。
     *
     * @param orderId 订单 ID
     * @param courierId 骑手用户 ID
     * @return 仅当影响行数为 1 时返回 {@code true}
     */
    @Override
    public boolean claim(long orderId, long courierId) {
        return jdbcClient
                        .sql(
                                """
                        UPDATE delivery
                           SET courier_id = :courierId,
                               assigned_at = NOW(),
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND courier_id IS NULL
                        """)
                        .param("courierId", courierId)
                        .param("orderId", orderId)
                        .update()
                == 1;
    }

    /**
     * 记录取餐时间；只有归属骑手、未取餐且订单为 {@code READY} 时更新。
     *
     * @param orderId 订单 ID
     * @param courierId 骑手用户 ID
     * @return 仅当影响行数为 1 时返回 {@code true}
     */
    @Override
    public boolean markPickedUp(long orderId, long courierId) {
        return jdbcClient
                        .sql(
                                """
                        UPDATE delivery
                           SET picked_up_at = NOW(),
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND courier_id = :courierId
                           AND assigned_at IS NOT NULL
                           AND picked_up_at IS NULL
                           AND delivered_at IS NULL
                           AND EXISTS (
                               SELECT 1
                                 FROM orders
                                WHERE orders.order_id = delivery.order_id
                                  AND orders.status = 'READY'
                           )
                        """)
                        .param("orderId", orderId)
                        .param("courierId", courierId)
                        .update()
                == 1;
    }

    /**
     * 记录送达时间；只有归属骑手、已取餐且订单为 {@code DELIVERING} 时更新。
     *
     * @param orderId 订单 ID
     * @param courierId 骑手用户 ID
     * @return 仅当影响行数为 1 时返回 {@code true}
     */
    @Override
    public boolean markDelivered(long orderId, long courierId) {
        return jdbcClient
                        .sql(
                                """
                        UPDATE delivery
                           SET delivered_at = NOW(),
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND courier_id = :courierId
                           AND picked_up_at IS NOT NULL
                           AND delivered_at IS NULL
                           AND EXISTS (
                               SELECT 1
                                 FROM orders
                                WHERE orders.order_id = delivery.order_id
                                  AND orders.status = 'DELIVERING'
                           )
                        """)
                        .param("orderId", orderId)
                        .param("courierId", courierId)
                        .update()
                == 1;
    }

    private static Delivery mapDelivery(ResultSet resultSet) throws SQLException {
        return new Delivery(
                resultSet.getLong("order_id"),
                nullableLong(resultSet, "courier_id"),
                JdbcTime.instant(resultSet, "assigned_at"),
                JdbcTime.instant(resultSet, "picked_up_at"),
                JdbcTime.instant(resultSet, "delivered_at"),
                JdbcTime.instant(resultSet, "created_at"),
                JdbcTime.instant(resultSet, "updated_at"));
    }

    private static Long nullableLong(ResultSet resultSet, String column) throws SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }
}
