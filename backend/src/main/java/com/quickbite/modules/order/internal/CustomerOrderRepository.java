package com.quickbite.modules.order.internal;

import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.persistence.JdbcTime;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 当前顾客订单摘要的只读查询仓储。
 */
@Repository
public class CustomerOrderRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public CustomerOrderRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询指定顾客的全部订单摘要，按下单时间倒序排列。
     *
     * @param userId 当前顾客用户 ID
     * @return 顾客订单摘要列表
     */
    public List<CustomerOrderSummaryView> listByUser(long userId) {
        return jdbcClient
                .sql(
                        """
                        SELECT o.order_id,
                               o.store_id,
                               s.name AS store_name,
                               o.status,
                               o.total_amount,
                               COALESCE(
                                   (
                                       SELECT SUM(oi.quantity)
                                         FROM order_item oi
                                        WHERE oi.order_id = o.order_id
                                   ),
                                   0
                               ) AS item_count,
                               o.delivery_address,
                               o.paid_at,
                               o.created_at,
                               o.updated_at
                          FROM orders o
                          JOIN store s ON s.store_id = o.store_id
                         WHERE o.user_id = :userId
                         ORDER BY o.created_at DESC, o.order_id DESC
                        """)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> new CustomerOrderSummaryView(
                        resultSet.getLong("order_id"),
                        resultSet.getLong("store_id"),
                        resultSet.getString("store_name"),
                        OrderStatus.valueOf(resultSet.getString("status")),
                        resultSet.getBigDecimal("total_amount"),
                        resultSet.getLong("item_count"),
                        resultSet.getString("delivery_address"),
                        JdbcTime.instant(resultSet, "paid_at"),
                        JdbcTime.instant(resultSet, "created_at"),
                        JdbcTime.instant(resultSet, "updated_at")))
                .list();
    }

    /**
     * 读取结算确认页所需门店基础信息。
     *
     * @param storeId 门店 ID
     * @return 门店存在时返回基础信息
     */
    public Optional<CheckoutStoreRow> findStoreForCheckout(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT store_id,
                               name,
                               is_open,
                               city,
                               address,
                               opening_hours
                          FROM store
                         WHERE store_id = :storeId
                        """)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> new CheckoutStoreRow(
                        resultSet.getLong("store_id"),
                        resultSet.getString("name"),
                        resultSet.getBoolean("is_open"),
                        resultSet.getString("city"),
                        resultSet.getString("address"),
                        resultSet.getString("opening_hours")))
                .optional();
    }

    /**
     * 读取当前顾客指定门店的购物车行，用于结算页只读预览。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 按加入顺序排列的购物车行
     */
    public List<CheckoutPreviewView.CheckoutItem> listCheckoutItems(long userId, long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT ci.item_id,
                               mi.category_id,
                               mi.name,
                               mi.description,
                               mi.price,
                               mi.image_url,
                               ci.quantity,
                               ROUND(mi.price * ci.quantity, 2) AS line_total,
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
                .query((resultSet, rowNumber) -> new CheckoutPreviewView.CheckoutItem(
                        resultSet.getLong("item_id"),
                        resultSet.getLong("category_id"),
                        resultSet.getString("name"),
                        resultSet.getString("description"),
                        resultSet.getBigDecimal("price"),
                        resultSet.getString("image_url"),
                        resultSet.getInt("quantity"),
                        resultSet.getBigDecimal("line_total"),
                        resultSet.getBoolean("is_available")))
                .list();
    }

    /**
     * 读取当前顾客结算页可选收货地址，默认地址优先。
     *
     * @param userId 当前顾客用户 ID
     * @return 按默认优先与最近更新时间倒序排列的地址
     */
    public List<CheckoutPreviewView.CheckoutAddress> listCheckoutAddresses(long userId) {
        return jdbcClient
                .sql(
                        """
                        SELECT address_id,
                               label,
                               recipient_name,
                               recipient_phone,
                               city,
                               address_line,
                               is_default,
                               created_at,
                               updated_at
                          FROM customer_address
                         WHERE user_id = :userId
                         ORDER BY is_default DESC, updated_at DESC, address_id DESC
                        """)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> new CheckoutPreviewView.CheckoutAddress(
                        resultSet.getLong("address_id"),
                        resultSet.getString("label"),
                        resultSet.getString("recipient_name"),
                        resultSet.getString("recipient_phone"),
                        resultSet.getString("city"),
                        resultSet.getString("address_line"),
                        resultSet.getBoolean("is_default"),
                        JdbcTime.instant(resultSet, "created_at"),
                        JdbcTime.instant(resultSet, "updated_at")))
                .list();
    }

    /**
     * 按订单 ID 查询订单详情头部，并返回真实所有者供服务层鉴权。
     *
     * @param orderId 订单 ID
     * @return 订单存在时返回详情头部
     */
    public Optional<OrderHeaderRow> findHeader(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT o.order_id,
                               o.user_id,
                               o.store_id,
                               s.name AS store_name,
                               o.status,
                               o.contact_name,
                               o.contact_phone,
                               o.delivery_address,
                               o.remark,
                               o.total_amount,
                               o.payment_method,
                               o.paid_at,
                               o.created_at,
                               o.updated_at
                          FROM orders o
                          JOIN store s ON s.store_id = o.store_id
                         WHERE o.order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> mapHeader(resultSet))
                .optional();
    }

    /**
     * 查询订单成交明细快照。
     *
     * @param orderId 订单 ID
     * @return 按明细 ID 稳定排序的订单明细
     */
    public List<CustomerOrderItemView> listItems(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT order_item_id,
                               item_id,
                               item_name,
                               unit_price,
                               quantity
                          FROM order_item
                         WHERE order_id = :orderId
                         ORDER BY order_item_id ASC
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> new CustomerOrderItemView(
                        resultSet.getLong("order_item_id"),
                        resultSet.getObject("item_id", Long.class),
                        resultSet.getString("item_name"),
                        resultSet.getBigDecimal("unit_price"),
                        resultSet.getInt("quantity")))
                .list();
    }

    /**
     * 查询当前顾客拥有的收货地址快照来源。
     *
     * @param userId 当前顾客用户 ID
     * @param addressId 地址 ID
     * @return 地址归属当前顾客时返回快照来源
     */
    public Optional<OwnedAddressRow> findOwnedAddress(long userId, long addressId) {
        return jdbcClient
                .sql(
                        """
                        SELECT recipient_name, recipient_phone, city, address_line
                          FROM customer_address
                         WHERE user_id = :userId
                           AND address_id = :addressId
                        """)
                .param("userId", userId)
                .param("addressId", addressId)
                .query((resultSet, rowNumber) -> new OwnedAddressRow(
                        resultSet.getString("recipient_name"),
                        resultSet.getString("recipient_phone"),
                        resultSet.getString("city"),
                        resultSet.getString("address_line")))
                .optional();
    }

    /**
     * 插入待付款订单并返回数据库生成的订单 ID。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 下单门店 ID
     * @param addressId 地址 ID
     * @param contactName 收货人姓名快照
     * @param contactPhone 收货人电话快照
     * @param deliveryAddress 完整收货地址快照
     * @param remark 可选备注
     * @param totalAmount 订单总额
     * @return 新订单 ID
     */
    public long insertOrder(
            long userId,
            long storeId,
            long addressId,
            String contactName,
            String contactPhone,
            String deliveryAddress,
            String remark,
            BigDecimal totalAmount) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO orders (
                            user_id, store_id, address_id, status, contact_name,
                            contact_phone, delivery_address, remark, total_amount,
                            payment_method, paid_at, created_at, updated_at
                        )
                        VALUES (
                            :userId, :storeId, :addressId, 'PENDING_PAYMENT', :contactName,
                            :contactPhone, :deliveryAddress, :remark, :totalAmount,
                            NULL, NULL, NOW(), NOW()
                        )
                        """)
                .param("userId", userId)
                .param("storeId", storeId)
                .param("addressId", addressId)
                .param("contactName", contactName)
                .param("contactPhone", contactPhone)
                .param("deliveryAddress", deliveryAddress)
                .param("remark", remark)
                .param("totalAmount", totalAmount)
                .update(keyHolder, "order_id");
        if (inserted != 1) {
            throw new IllegalStateException("Order row was not inserted.");
        }
        return Objects.requireNonNull(keyHolder.getKey(), "order_id was not generated")
                .longValue();
    }

    /**
     * 插入订单成交明细快照。
     *
     * @param orderId 订单 ID
     * @param itemId 菜品 ID
     * @param itemName 菜品名称快照
     * @param unitPrice 成交单价
     * @param quantity 数量
     */
    public void insertOrderItem(long orderId, long itemId, String itemName, BigDecimal unitPrice, int quantity) {
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO order_item (
                            order_id, item_id, item_name, unit_price, quantity
                        )
                        VALUES (
                            :orderId, :itemId, :itemName, :unitPrice, :quantity
                        )
                        """)
                .param("orderId", orderId)
                .param("itemId", itemId)
                .param("itemName", itemName)
                .param("unitPrice", unitPrice)
                .param("quantity", quantity)
                .update();
        if (inserted != 1) {
            throw new IllegalStateException("Order item was not inserted.");
        }
    }

    /**
     * 将本人待付款订单条件更新为已付款。
     *
     * @param userId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @param paymentMethod 支付方式
     * @return 受影响行数；仅待付款本人订单可更新为 1
     */
    public int markPaid(long userId, long orderId, String paymentMethod) {
        return jdbcClient
                .sql(
                        """
                        UPDATE orders
                           SET status = 'PAID',
                               payment_method = :paymentMethod,
                               paid_at = NOW(),
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND user_id = :userId
                           AND status = 'PENDING_PAYMENT'
                        """)
                .param("userId", userId)
                .param("orderId", orderId)
                .param("paymentMethod", paymentMethod)
                .update();
    }

    /**
     * 将本人待付款订单条件更新为已取消。
     *
     * @param userId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @return 受影响行数；仅待付款本人订单可更新为 1
     */
    public int markCancelled(long userId, long orderId) {
        return jdbcClient
                .sql(
                        """
                        UPDATE orders
                           SET status = 'CANCELLED',
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND user_id = :userId
                           AND status = 'PENDING_PAYMENT'
                        """)
                .param("userId", userId)
                .param("orderId", orderId)
                .update();
    }

    private static OrderHeaderRow mapHeader(ResultSet resultSet) throws SQLException {
        return new OrderHeaderRow(
                resultSet.getLong("user_id"),
                resultSet.getLong("order_id"),
                resultSet.getLong("store_id"),
                resultSet.getString("store_name"),
                OrderStatus.valueOf(resultSet.getString("status")),
                resultSet.getString("contact_name"),
                resultSet.getString("contact_phone"),
                resultSet.getString("delivery_address"),
                resultSet.getString("remark"),
                resultSet.getBigDecimal("total_amount"),
                resultSet.getString("payment_method"),
                JdbcTime.instant(resultSet, "paid_at"),
                JdbcTime.instant(resultSet, "created_at"),
                JdbcTime.instant(resultSet, "updated_at"));
    }

    /**
     * 订单详情头部与真实所有者。
     *
     * @param ownerUserId 订单所属顾客用户 ID
     * @param orderId 订单 ID
     * @param storeId 门店 ID
     * @param storeName 门店名称
     * @param status 当前状态
     * @param contactName 收货人姓名快照
     * @param contactPhone 收货人电话快照
     * @param deliveryAddress 完整地址快照
     * @param remark 备注；可空
     * @param totalAmount 订单总额
     * @param paymentMethod 支付方式；未付款为空
     * @param paidAt 付款时间；未付款为空
     * @param createdAt 下单时间
     * @param updatedAt 最近更新时间
     */
    record OrderHeaderRow(
            long ownerUserId,
            long orderId,
            long storeId,
            String storeName,
            OrderStatus status,
            String contactName,
            String contactPhone,
            String deliveryAddress,
            String remark,
            BigDecimal totalAmount,
            String paymentMethod,
            Instant paidAt,
            Instant createdAt,
            Instant updatedAt) {}

    /**
     * 结算确认页所需的门店基础信息。
     *
     * @param storeId 门店 ID
     * @param name 门店名称
     * @param isOpen 是否营业
     * @param city 城市
     * @param address 街道地址
     * @param openingHours 营业时间
     */
    record CheckoutStoreRow(
            long storeId, String name, boolean isOpen, String city, String address, String openingHours) {}

    /**
     * 当前顾客拥有的地址快照来源。
     *
     * @param recipientName 收货人姓名
     * @param recipientPhone 收货人电话
     * @param city 城市
     * @param addressLine 街道地址
     */
    record OwnedAddressRow(String recipientName, String recipientPhone, String city, String addressLine) {}
}
