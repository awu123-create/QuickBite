package com.quickbite.modules.order.internal;

import com.quickbite.modules.order.OrderFulfillmentTransitions;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 订单履约状态条件流转仓储，封装 {@code orders} 表的状态写操作与归属校验。
 */
@Repository
class OrderFulfillmentRepository implements OrderFulfillmentTransitions {

    private final JdbcClient jdbcClient;

    /**
     * 构造订单履约流转仓储。
     *
     * @param jdbcClient 显式 SQL 客户端
     */
    OrderFulfillmentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** {@inheritDoc} */
    @Override
    public boolean acceptOrder(long storeId, long orderId) {
        return jdbcClient
                        .sql(
                                """
                        UPDATE orders
                           SET status = 'PREPARING',
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND store_id = :storeId
                           AND status = 'PAID'
                        """)
                        .param("orderId", orderId)
                        .param("storeId", storeId)
                        .update()
                == 1;
    }

    /** {@inheritDoc} */
    @Override
    public boolean markReady(long storeId, long orderId) {
        return jdbcClient
                        .sql(
                                """
                        UPDATE orders
                           SET status = 'READY',
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND store_id = :storeId
                           AND status = 'PREPARING'
                        """)
                        .param("orderId", orderId)
                        .param("storeId", storeId)
                        .update()
                == 1;
    }

    /** {@inheritDoc} */
    @Override
    public boolean startDelivery(long orderId) {
        return jdbcClient
                        .sql(
                                """
                        UPDATE orders
                           SET status = 'DELIVERING',
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND status = 'READY'
                        """)
                        .param("orderId", orderId)
                        .update()
                == 1;
    }

    /** {@inheritDoc} */
    @Override
    public boolean completeDelivery(long orderId) {
        return jdbcClient
                        .sql(
                                """
                        UPDATE orders
                           SET status = 'DELIVERED',
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND status = 'DELIVERING'
                        """)
                        .param("orderId", orderId)
                        .update()
                == 1;
    }

    /** {@inheritDoc} */
    @Override
    public boolean orderExists(long storeId, long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT EXISTS (
                            SELECT 1
                              FROM orders
                             WHERE order_id = :orderId
                               AND store_id = :storeId
                        )
                        """)
                .param("orderId", orderId)
                .param("storeId", storeId)
                .query(Boolean.class)
                .single();
    }
}
