package com.quickbite.modules.review.internal;

import com.quickbite.modules.order.OrderStatus;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 评价提交前读取订单所有者与状态资格的只读仓储。
 */
@Repository
public class ReviewOrderQueryRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public ReviewOrderQueryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询订单所有者与当前状态。
     *
     * @param orderId 订单 ID
     * @return 订单存在时返回资格校验记录
     */
    public Optional<OrderEligibility> findByOrderId(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT user_id, status
                          FROM orders
                         WHERE order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> new OrderEligibility(
                        resultSet.getLong("user_id"), OrderStatus.valueOf(resultSet.getString("status"))))
                .optional();
    }

    /**
     * 订单所有者与状态资格。
     *
     * @param ownerUserId 订单所属顾客用户 ID
     * @param status 订单当前状态
     */
    public record OrderEligibility(long ownerUserId, OrderStatus status) {}
}
