package com.quickbite.modules.delivery.internal;

import com.quickbite.modules.delivery.DeliveryState;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.persistence.JdbcTime;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 商家订单工作台的只读订单快照查询仓储。
 *
 * <p>本仓储只读取订单主记录、订单明细和配送记录，不执行任何写表 SQL；
 * 订单状态写操作由订单模块 {@code OrderFulfillmentTransitions} 统一封装。
 */
@Repository
public class MerchantOrderRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public MerchantOrderRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询指定门店的已付款及后续履约状态订单。
     *
     * @param storeId 门店 ID
     * @param status 可选订单状态筛选；为 {@code null} 时返回全部商家可见状态
     * @return 按最近更新时间倒序排列的商家订单快照
     */
    public List<MerchantOrderView> listByStore(long storeId, OrderStatus status) {
        String statusFilter = status == null ? "" : status.name();
        List<OrderRow> rows = jdbcClient
                .sql(
                        """
                        SELECT o.order_id,
                               o.store_id,
                               o.status,
                               o.contact_name,
                               o.contact_phone,
                               o.delivery_address,
                               o.remark,
                               o.total_amount,
                               o.payment_method,
                               o.paid_at,
                               o.created_at,
                               o.updated_at,
                               d.order_id AS delivery_order_id,
                               d.courier_id,
                               d.assigned_at,
                               d.picked_up_at,
                               d.delivered_at,
                               d.updated_at AS delivery_updated_at
                          FROM orders o
                          LEFT JOIN delivery d ON d.order_id = o.order_id
                         WHERE o.store_id = :storeId
                           AND o.status IN (
                               'PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED'
                           )
                           AND (:status = '' OR o.status = :status)
                         ORDER BY o.updated_at DESC, o.order_id DESC
                        """)
                .param("storeId", storeId)
                .param("status", statusFilter)
                .query((resultSet, rowNumber) -> mapOrderRow(resultSet))
                .list();
        return assemble(rows);
    }

    /**
     * 查询指定门店下的一张商家可见订单。
     *
     * @param storeId 门店 ID
     * @param orderId 订单 ID
     * @return 订单快照；订单不属于该门店、不存在或尚未付款时为空
     */
    public Optional<MerchantOrderView> findByStoreAndOrder(long storeId, long orderId) {
        Optional<OrderRow> row = jdbcClient
                .sql(
                        """
                        SELECT o.order_id,
                               o.store_id,
                               o.status,
                               o.contact_name,
                               o.contact_phone,
                               o.delivery_address,
                               o.remark,
                               o.total_amount,
                               o.payment_method,
                               o.paid_at,
                               o.created_at,
                               o.updated_at,
                               d.order_id AS delivery_order_id,
                               d.courier_id,
                               d.assigned_at,
                               d.picked_up_at,
                               d.delivered_at,
                               d.updated_at AS delivery_updated_at
                          FROM orders o
                          LEFT JOIN delivery d ON d.order_id = o.order_id
                         WHERE o.store_id = :storeId
                           AND o.order_id = :orderId
                           AND o.status IN (
                               'PAID', 'PREPARING', 'READY', 'DELIVERING', 'DELIVERED'
                           )
                        """)
                .param("storeId", storeId)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> mapOrderRow(resultSet))
                .optional();
        return row.flatMap(value -> assemble(List.of(value)).stream().findFirst());
    }

    private List<MerchantOrderView> assemble(List<OrderRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = new ArrayList<>(rows.size());
        for (OrderRow row : rows) {
            orderIds.add(row.orderId());
        }
        Map<Long, List<OrderItemView>> itemsByOrder = loadItems(orderIds);
        return rows.stream()
                .map(row -> row.toView(itemsByOrder.getOrDefault(row.orderId(), List.of())))
                .toList();
    }

    private Map<Long, List<OrderItemView>> loadItems(List<Long> orderIds) {
        List<OrderItemRow> rows = jdbcClient
                .sql(
                        """
                        SELECT order_id,
                               item_id,
                               item_name,
                               unit_price,
                               quantity
                          FROM order_item
                         WHERE order_id IN (:orderIds)
                         ORDER BY order_id, order_item_id
                        """)
                .param("orderIds", orderIds)
                .query((resultSet, rowNumber) -> new OrderItemRow(
                        resultSet.getLong("order_id"),
                        new OrderItemView(
                                resultSet.getObject("item_id", Long.class),
                                resultSet.getString("item_name"),
                                resultSet.getBigDecimal("unit_price"),
                                resultSet.getInt("quantity"))))
                .list();
        Map<Long, List<OrderItemView>> grouped = new LinkedHashMap<>();
        for (OrderItemRow row : rows) {
            grouped.computeIfAbsent(row.orderId(), ignored -> new ArrayList<>()).add(row.item());
        }
        return grouped;
    }

    private static OrderRow mapOrderRow(ResultSet resultSet) throws SQLException {
        OrderStatus status = OrderStatus.valueOf(resultSet.getString("status"));
        Long deliveryOrderId = resultSet.getObject("delivery_order_id", Long.class);
        DeliveryState delivery = deliveryOrderId == null
                ? null
                : new DeliveryState(
                        deliveryOrderId,
                        status,
                        resultSet.getObject("courier_id", Long.class),
                        JdbcTime.instant(resultSet, "assigned_at"),
                        JdbcTime.instant(resultSet, "picked_up_at"),
                        JdbcTime.instant(resultSet, "delivered_at"),
                        JdbcTime.instant(resultSet, "delivery_updated_at"));
        return new OrderRow(
                resultSet.getLong("order_id"),
                resultSet.getLong("store_id"),
                status,
                resultSet.getString("contact_name"),
                resultSet.getString("contact_phone"),
                resultSet.getString("delivery_address"),
                resultSet.getString("remark"),
                resultSet.getBigDecimal("total_amount"),
                resultSet.getString("payment_method"),
                JdbcTime.instant(resultSet, "paid_at"),
                JdbcTime.instant(resultSet, "created_at"),
                JdbcTime.instant(resultSet, "updated_at"),
                delivery);
    }

    private record OrderItemRow(long orderId, OrderItemView item) {}

    private record OrderRow(
            long orderId,
            long storeId,
            OrderStatus status,
            String contactName,
            String contactPhone,
            String deliveryAddress,
            String remark,
            BigDecimal totalAmount,
            String paymentMethod,
            Instant paidAt,
            Instant createdAt,
            Instant updatedAt,
            DeliveryState delivery) {

        private MerchantOrderView toView(List<OrderItemView> items) {
            return new MerchantOrderView(
                    orderId,
                    storeId,
                    status,
                    contactName,
                    contactPhone,
                    deliveryAddress,
                    remark,
                    totalAmount,
                    paymentMethod,
                    paidAt,
                    createdAt,
                    updatedAt,
                    items,
                    delivery);
        }
    }
}
