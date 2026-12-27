/*
 * 测试数据：
 * - 顾客 1 的查询结果固定包含订单 1010（READY）与订单 1014（CANCELLED）。
 * - 锁单使用地址 1、门店 1、购物车行 11/13：Herb Chicken Rice 32.00×2 与 Jasmine Iced Tea 12.00×1。
 * - 地址 1 的坐标为纬度 31.2331、经度 121.4669，锁单时写入订单收货快照。
 * - 付款订单 2000 原为 PENDING_PAYMENT，总额 76.00；取消场景复用同金额订单。
 * - 非法用户 ID 使用 0；越权读取使用顾客 2 查看顾客 1 的订单 2000。
 *
 * 期望结果：
 * - 合法用户查询原样返回仓储结果，并传入正确的用户 ID。
 * - 非法用户 ID 在访问仓储前返回 400/40000。
 * - 锁单生成 76.00 的 PENDING_PAYMENT 订单、写入两条明细并仅删除两条已锁购物车行。
 * - 付款与取消均发布对应 OrderStatusChangedEvent；重复付款返回 409/40900。
 * - 越权详情返回 403/40300；共运行 7 个测试，期望 7 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造仓储、购物车锁单端口与事件发布器替身。
 * 2. 调用列表、详情、锁单、付款与取消，断言返回对象、异常和事件载荷。
 * 3. 纯单元测试，不启动 Spring 上下文，不连接 MySQL。
 */
package com.quickbite.modules.order.internal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.modules.cart.CartCheckoutItem;
import com.quickbite.modules.cart.CartCheckoutPort;
import com.quickbite.modules.cart.CartCheckoutSnapshot;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.OrderStatusChangedEvent;
import com.quickbite.modules.order.PaymentMethod;
import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

/**
 * 验证顾客订单列表、详情、锁单、付款与取消服务的事务边界和领域事件。
 */
@ExtendWith(MockitoExtension.class)
class CustomerOrderServiceTest {

    @Mock
    private CustomerOrderRepository customerOrderRepository;

    @Mock
    private CartCheckoutPort cartCheckoutPort;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private CustomerOrderService customerOrderService;

    /** 初始化使用替身仓储的顾客订单服务。 */
    @BeforeEach
    void setUp() {
        customerOrderService = new CustomerOrderService(customerOrderRepository, cartCheckoutPort, eventPublisher);
    }

    /** 合法顾客查询必须返回仓储给出的订单列表。 */
    @Test
    void returnsOrdersForCustomer() {
        List<CustomerOrderSummaryView> expected = List.of(summary(1010L, OrderStatus.READY));
        when(customerOrderRepository.listByUser(1L)).thenReturn(expected);

        List<CustomerOrderSummaryView> result = customerOrderService.listOrders(1L);

        assertSame(expected, result);
        verify(customerOrderRepository).listByUser(1L);
    }

    /** 非法用户 ID 必须在访问仓储前返回 400。 */
    @Test
    void rejectsInvalidUserIdBeforeQuery() {
        ApiException exception = assertThrows(ApiException.class, () -> customerOrderService.listOrders(0L));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(customerOrderRepository);
    }

    /** 锁单必须按锁定购物车快照创建订单、明细并清理已锁行。 */
    @Test
    void createsPendingPaymentOrderFromLockedCart() {
        List<CartCheckoutItem> cartItems = List.of(
                new CartCheckoutItem(11L, 1L, "Herb Chicken Rice", new BigDecimal("32.00"), 2, true),
                new CartCheckoutItem(13L, 3L, "Jasmine Iced Tea", new BigDecimal("12.00"), 1, true));
        when(customerOrderRepository.findOwnedAddress(1L, 1L))
                .thenReturn(java.util.Optional.of(new CustomerOrderRepository.OwnedAddressRow(
                        "Alex Morgan",
                        "13800001001",
                        "Shanghai",
                        "88 West Nanjing Road, Apt 602",
                        new BigDecimal("31.2331000"),
                        new BigDecimal("121.4669000"))));
        when(cartCheckoutPort.lockForCheckout(1L, 1L)).thenReturn(new CartCheckoutSnapshot(1L, true, cartItems));
        when(customerOrderRepository.insertOrder(
                        1L,
                        1L,
                        1L,
                        "Alex Morgan",
                        "13800001001",
                        "88 West Nanjing Road, Apt 602, Shanghai",
                        new BigDecimal("31.2331000"),
                        new BigDecimal("121.4669000"),
                        "No cilantro",
                        new BigDecimal("76.00")))
                .thenReturn(2000L);
        when(customerOrderRepository.findHeader(2000L))
                .thenReturn(java.util.Optional.of(detailHeader(1L, 2000L, OrderStatus.PENDING_PAYMENT, null, null)));
        when(customerOrderRepository.listItems(2000L))
                .thenReturn(List.of(
                        new CustomerOrderItemView(31L, 1L, "Herb Chicken Rice", new BigDecimal("32.00"), 2),
                        new CustomerOrderItemView(32L, 3L, "Jasmine Iced Tea", new BigDecimal("12.00"), 1)));

        CustomerOrderDetailView created =
                customerOrderService.createOrder(1L, new CreateOrderRequest(1L, 1L, " No cilantro "));

        assertEquals(2000L, created.orderId());
        assertEquals(OrderStatus.PENDING_PAYMENT, created.status());
        assertEquals(0, new BigDecimal("76.00").compareTo(created.totalAmount()));
        assertEquals(2, created.items().size());
        verify(customerOrderRepository).insertOrderItem(2000L, 1L, "Herb Chicken Rice", new BigDecimal("32.00"), 2);
        verify(customerOrderRepository).insertOrderItem(2000L, 3L, "Jasmine Iced Tea", new BigDecimal("12.00"), 1);
        verify(cartCheckoutPort).removeLockedItems(1L, List.of(11L, 13L));
        verifyNoInteractions(eventPublisher);
    }

    /** 顾客不得读取其他顾客的订单详情。 */
    @Test
    void rejectsForeignOrderDetail() {
        when(customerOrderRepository.findHeader(1010L))
                .thenReturn(java.util.Optional.of(
                        detailHeader(2L, 1010L, OrderStatus.READY, "CARD", Instant.parse("2026-12-27T04:58:00Z"))));

        ApiException exception = assertThrows(ApiException.class, () -> customerOrderService.getOrder(1L, 1010L));

        assertEquals(HttpStatus.FORBIDDEN, exception.status());
        assertEquals(40300, exception.code());
        verifyNoInteractions(cartCheckoutPort, eventPublisher);
    }

    /** 付款成功后必须发布 PAID 事件并返回付款方式。 */
    @Test
    void paysPendingOrderAndPublishesPaidEvent() {
        Instant paidAt = Instant.parse("2026-12-27T05:02:00Z");
        when(customerOrderRepository.markPaid(1L, 2000L, PaymentMethod.CARD.name()))
                .thenReturn(1);
        when(customerOrderRepository.findHeader(2000L))
                .thenReturn(java.util.Optional.of(detailHeader(1L, 2000L, OrderStatus.PAID, "CARD", paidAt)));
        when(customerOrderRepository.listItems(2000L)).thenReturn(List.of());
        ArgumentCaptor<OrderStatusChangedEvent> eventCaptor = ArgumentCaptor.forClass(OrderStatusChangedEvent.class);

        CustomerOrderDetailView paid = customerOrderService.payOrder(1L, 2000L, new PayOrderRequest(" CARD "));

        assertEquals(OrderStatus.PAID, paid.status());
        assertEquals("CARD", paid.paymentMethod());
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(2000L, eventCaptor.getValue().orderId());
        assertEquals(1L, eventCaptor.getValue().storeId());
        assertEquals(OrderStatus.PAID.name(), eventCaptor.getValue().status());
        assertDoesNotThrow(() -> eventCaptor.getValue().occurredAt().toString());
    }

    /** 重复付款或已取消订单再次付款必须返回 409。 */
    @Test
    void rejectsNonPayableOrderWithConflict() {
        when(customerOrderRepository.markPaid(1L, 2000L, PaymentMethod.WALLET.name()))
                .thenReturn(0);
        when(customerOrderRepository.findHeader(2000L))
                .thenReturn(java.util.Optional.of(detailHeader(1L, 2000L, OrderStatus.CANCELLED, null, null)));

        ApiException exception = assertThrows(
                ApiException.class, () -> customerOrderService.payOrder(1L, 2000L, new PayOrderRequest("wallet")));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verifyNoInteractions(eventPublisher);
    }

    /** 取消待付款订单必须发布 CANCELLED 事件。 */
    @Test
    void cancelsPendingOrderAndPublishesCancelledEvent() {
        when(customerOrderRepository.markCancelled(1L, 2000L)).thenReturn(1);
        when(customerOrderRepository.findHeader(2000L))
                .thenReturn(java.util.Optional.of(detailHeader(1L, 2000L, OrderStatus.CANCELLED, null, null)));
        when(customerOrderRepository.listItems(2000L)).thenReturn(List.of());
        ArgumentCaptor<OrderStatusChangedEvent> eventCaptor = ArgumentCaptor.forClass(OrderStatusChangedEvent.class);

        CustomerOrderDetailView cancelled = customerOrderService.cancelOrder(1L, 2000L);

        assertEquals(OrderStatus.CANCELLED, cancelled.status());
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(OrderStatus.CANCELLED.name(), eventCaptor.getValue().status());
        assertNotNull(eventCaptor.getValue().occurredAt());
    }

    private static CustomerOrderRepository.OrderHeaderRow detailHeader(
            long ownerUserId, long orderId, OrderStatus status, String paymentMethod, Instant paidAt) {
        Instant now = Instant.parse("2026-12-27T05:00:00Z");
        return new CustomerOrderRepository.OrderHeaderRow(
                ownerUserId,
                orderId,
                1L,
                "QuickBite Central Kitchen",
                status,
                "Alex Morgan",
                "13800001001",
                "88 West Nanjing Road, Apt 602, Shanghai",
                "No cilantro",
                new BigDecimal("76.00"),
                paymentMethod,
                paidAt,
                now.minusSeconds(300),
                paidAt == null ? now.minusSeconds(300) : paidAt);
    }

    private static CustomerOrderSummaryView summary(long orderId, OrderStatus status) {
        Instant now = Instant.parse("2026-12-27T05:00:00Z");
        return new CustomerOrderSummaryView(
                orderId,
                1L,
                "QuickBite Central Kitchen",
                status,
                new BigDecimal("50.00"),
                2L,
                "88 West Nanjing Road, Apt 602, Shanghai",
                now.minusSeconds(60),
                now.minusSeconds(120),
                now);
    }
}
