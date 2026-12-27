/*
 * 测试数据：
 * - V4 种子顾客 1 最新订单为 1010（READY，总额 50.00，两件菜品），门店为 QuickBite Central Kitchen。
 * - 同一事务新增一笔顾客 1 的 PENDING_PAYMENT 订单，总额 36.00，并写入数量为 2 的一条订单明细。
 * - 新订单收货坐标快照固定为 31.2331000/121.4669000。
 * - 使用 Spring Boot 完整上下文与真实 MySQL 8.4（Flyway V1-V6）；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - 种子查询返回订单 1010，并正确映射门店、状态、金额、件数与付款/创建时间。
 * - 新下单订单无需提供 ID，自动成为顾客 1 列表第一条且状态为 PENDING_PAYMENT。
 * - 测试事务结束时回滚，不污染种子数据库；共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 初始化真实 MySQL。
 * 2. 调用 CustomerOrderService.listOrders 验证种子订单摘要。
 * 3. 通过 JdbcClient 插入新订单与明细，再次查询列表并断言最新订单排在最前。
 */
package com.quickbite.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.internal.CustomerOrderService;
import com.quickbite.modules.order.internal.CustomerOrderSummaryView;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 验证当前顾客订单列表在真实 MySQL 上的归属过滤、最新排序和下单后自动展示。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")
class CustomerOrderListIntegrationTest {

    @Autowired
    private CustomerOrderService customerOrderService;

    @Autowired
    private JdbcClient jdbcClient;

    /** 种子顾客列表必须只返回本人订单并映射完整摘要。 */
    @Test
    void listsSeedOrdersForCurrentCustomer() {
        List<CustomerOrderSummaryView> orders = customerOrderService.listOrders(1L);

        CustomerOrderSummaryView latest = orders.getFirst();
        assertEquals(1010L, latest.orderId());
        assertEquals(1L, latest.storeId());
        assertEquals("QuickBite Central Kitchen", latest.storeName());
        assertEquals(OrderStatus.READY, latest.status());
        assertEquals(0, new BigDecimal("50.00").compareTo(latest.totalAmount()));
        assertEquals(2L, latest.itemCount());
        assertEquals("88 West Nanjing Road, Apt 602, Shanghai", latest.deliveryAddress());
        assertNotNull(latest.paidAt());
        assertNotNull(latest.createdAt());
        assertNotNull(latest.updatedAt());
    }

    /** 新下单的待付款订单必须自动出现在当前顾客列表第一条。 */
    @Test
    void newlyPlacedOrderAppearsFirstWithoutManualLookup() {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO orders (
                            user_id, store_id, address_id, status, contact_name,
                            contact_phone, delivery_address, delivery_latitude,
                            delivery_longitude, remark, total_amount, payment_method,
                            paid_at, created_at, updated_at
                        )
                        VALUES (
                            1, 1, 1, 'PENDING_PAYMENT', 'Alex Morgan',
                            '13800001001', '88 West Nanjing Road, Apt 602, Shanghai',
                            31.2331000, 121.4669000, NULL, 36.00, NULL, NULL, NOW(), NOW()
                        )
                        """)
                .update(keyHolder, "order_id");
        assertEquals(1, inserted);
        long orderId = Objects.requireNonNull(keyHolder.getKey(), "order_id must be generated")
                .longValue();

        jdbcClient
                .sql(
                        """
                        INSERT INTO order_item (
                            order_id, item_id, item_name, unit_price, quantity
                        )
                        VALUES (:orderId, 7, 'Americano', 18.00, 2)
                        """)
                .param("orderId", orderId)
                .update();

        CustomerOrderSummaryView latest = customerOrderService.listOrders(1L).getFirst();

        assertEquals(orderId, latest.orderId());
        assertEquals(OrderStatus.PENDING_PAYMENT, latest.status());
        assertEquals(2L, latest.itemCount());
        assertEquals(0, new BigDecimal("36.00").compareTo(latest.totalAmount()));
        assertNull(latest.paidAt());
    }
}
