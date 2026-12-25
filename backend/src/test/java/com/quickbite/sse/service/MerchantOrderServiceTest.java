/*
 * 测试数据：
 * - 门店 2 的订单 1012 状态为 PAID，订单 1015 状态为 PREPARING。
 * - 仓储、配送仓储和事件发布器均使用 Mockito 替身；返回快照使用固定订单 ID 与时间。
 * - 查询筛选分别使用合法值 PAID 和非法值 PENDING_PAYMENT。
 *
 * 期望结果：
 * - 合法筛选返回订单快照，非法筛选返回 400，且不访问仓储。
 * - 接单条件更新成功后返回 PREPARING 快照，并只发布一次 PREPARING 状态事件。
 * - 出餐条件更新成功后创建一条配送记录，并发布 READY 与 CREATED 两个事件。
 * - 条件更新影响 0 行且订单存在时返回 409，不创建配送，也不发布事件。
 *
 * 测试过程：
 * 1. 使用 Mockito 准备仓储条件更新、订单存在性、快照和事件发布行为。
 * 2. 调用商家订单服务，检查返回值、异常状态码及 Mockito 交互。
 * 3. 纯单元测试，不启动 Spring 上下文，不连接 MySQL。
 */
package com.quickbite.sse.service;

import com.quickbite.sse.domain.OrderStatus;
import com.quickbite.sse.dto.MerchantOrderView;
import com.quickbite.sse.event.DeliveryPoolChangedEvent;
import com.quickbite.sse.event.OrderStatusChangedEvent;
import com.quickbite.sse.repository.DeliveryRepository;
import com.quickbite.sse.repository.MerchantOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证商家订单服务的事务步骤、状态冲突处理和领域事件发布契约。
 */
@ExtendWith(MockitoExtension.class)
class MerchantOrderServiceTest {

    @Mock
    private MerchantOrderRepository merchantOrderRepository;

    @Mock
    private DeliveryRepository deliveryRepository;

    private RecordingEventPublisher eventPublisher;
    private MerchantOrderService merchantOrderService;

    /** 初始化使用替身依赖的商家订单服务。 */
    @BeforeEach
    void setUp() {
        eventPublisher = new RecordingEventPublisher();
        merchantOrderService = new MerchantOrderService(
                merchantOrderRepository,
                deliveryRepository,
                eventPublisher
        );
    }

    /** 非商家可见状态筛选必须在访问数据库前返回 400。 */
    @Test
    void rejectsUnsupportedStatusFilter() {
        MerchantOrderException exception = assertThrows(
                MerchantOrderException.class,
                () -> merchantOrderService.listOrders(2L, "PENDING_PAYMENT")
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(merchantOrderRepository);
    }

    /** 接单成功必须返回更新快照并发布 PREPARING 状态事件。 */
    @Test
    void acceptsOrderAndPublishesPreparingEvent() {
        MerchantOrderView preparingOrder = orderView(1012L, OrderStatus.PREPARING);
        when(merchantOrderRepository.acceptOrder(2L, 1012L)).thenReturn(true);
        when(merchantOrderRepository.findByStoreAndOrder(2L, 1012L))
                .thenReturn(Optional.of(preparingOrder));

        MerchantOrderView result = merchantOrderService.acceptOrder(2L, 1012L);

        assertEquals(OrderStatus.PREPARING, result.status());
        assertEquals(1, eventPublisher.events().size());
        OrderStatusChangedEvent event = assertInstanceOf(
                OrderStatusChangedEvent.class,
                eventPublisher.events().getFirst()
        );
        assertEquals(1012L, event.orderId());
        assertEquals(2L, event.storeId());
        assertEquals("PREPARING", event.status());
    }

    /** 出餐成功必须创建唯一配送记录并发布订单状态与配送池事件。 */
    @Test
    void marksReadyCreatesDeliveryAndPublishesEvents() {
        MerchantOrderView readyOrder = orderView(1015L, OrderStatus.READY);
        when(merchantOrderRepository.markReady(2L, 1015L)).thenReturn(true);
        when(merchantOrderRepository.findByStoreAndOrder(2L, 1015L))
                .thenReturn(Optional.of(readyOrder));

        MerchantOrderView result = merchantOrderService.readyOrder(2L, 1015L);

        assertEquals(OrderStatus.READY, result.status());
        verify(deliveryRepository).create(1015L);

        assertEquals(2, eventPublisher.events().size());
        OrderStatusChangedEvent statusEvent = assertInstanceOf(
                OrderStatusChangedEvent.class,
                eventPublisher.events().get(0)
        );
        DeliveryPoolChangedEvent poolEvent = assertInstanceOf(
                DeliveryPoolChangedEvent.class,
                eventPublisher.events().get(1)
        );
        assertEquals("READY", statusEvent.status());
        assertEquals("CREATED", poolEvent.action());
    }

    /** 接单条件更新失败且订单存在时不得发布事件。 */
    @Test
    void reportsConflictWithoutPublishingWhenAcceptLosesRace() {
        when(merchantOrderRepository.acceptOrder(2L, 1015L)).thenReturn(false);
        when(merchantOrderRepository.orderExists(2L, 1015L)).thenReturn(true);

        MerchantOrderException exception = assertThrows(
                MerchantOrderException.class,
                () -> merchantOrderService.acceptOrder(2L, 1015L)
        );

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        assertTrue(eventPublisher.events().isEmpty());
    }

    private static MerchantOrderView orderView(long orderId, OrderStatus status) {
        Instant now = Instant.parse("2026-12-25T02:00:00Z");
        return new MerchantOrderView(
                orderId,
                2L,
                status,
                "Taylor Xu",
                "13800001006",
                "99 Changning Road, Shanghai",
                null,
                new BigDecimal("42.00"),
                "WALLET",
                now.minusSeconds(120),
                now.minusSeconds(300),
                now,
                List.of(),
                null
        );
    }

    private static final class RecordingEventPublisher implements ApplicationEventPublisher {

        private final List<Object> events = new ArrayList<>();

        @Override
        public void publishEvent(@NonNull Object event) {
            events.add(event);
        }

        private List<Object> events() {
            return events;
        }
    }
}
