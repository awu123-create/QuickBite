/*
 * 测试数据：
 * - 骑手 3 为 EBIKE、听单中且有 1 张在途配送单 1011；骑手 4 为 BICYCLE、休息中且无在途单。
 * - 待抢订单 1010 属于门店 1 且状态为 READY；配送与订单流转端口使用 Mockito 替身。
 * - 更新请求分别使用合法车型 MOTORCYCLE、非法车型 SCOOTER 以及省略车型的部分更新。
 *
 * 期望结果：
 * - 资料查询返回车型、听单状态与在途单数量；未知骑手返回 403。
 * - 合法更新在锁定骑手行后统一写入；有在途单时切换休息返回 409，非法车型返回 400。
 * - 听单中的骑手抢单成功发布 CLAIMED 事件；休息、竞态失败和不存在分别返回 409 或 404。
 * - 取餐与送达必须依次推进配送和订单状态，并分别发布 DELIVERING、DELIVERED 状态事件。
 * - 订单流转失败、非本人配送或不存在配送均返回稳定错误，且不发布领域事件。
 *
 * 测试过程：
 * 1. 使用 Mockito 准备骑手仓储、只读聚合查询、配送履约端口和订单流转端口。
 * 2. 调用 CourierService 的资料、抢单、取餐与送达方法，检查返回值、异常状态码和事件。
 * 3. 纯单元测试，不启动 Spring 上下文，不连接 MySQL。
 */
package com.quickbite.modules.courier.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.modules.courier.VehicleType;
import com.quickbite.modules.delivery.DeliveryFulfillment;
import com.quickbite.modules.delivery.DeliveryPoolChangedEvent;
import com.quickbite.modules.delivery.DeliveryState;
import com.quickbite.modules.order.OrderFulfillmentTransitions;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.OrderStatusChangedEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

/**
 * 验证骑手资料、听单状态、抢单与取送履约的事务步骤和领域事件契约。
 */
@ExtendWith(MockitoExtension.class)
class CourierServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T06:00:00Z");

    @Mock
    private CourierRepository courierRepository;

    @Mock
    private CourierDeliveryQueryRepository deliveryQueryRepository;

    @Mock
    private DeliveryFulfillment deliveryFulfillment;

    @Mock
    private OrderFulfillmentTransitions orderFulfillmentTransitions;

    private RecordingEventPublisher eventPublisher;
    private CourierService courierService;

    /** 初始化使用替身依赖的骑手履约服务。 */
    @BeforeEach
    void setUp() {
        eventPublisher = new RecordingEventPublisher();
        courierService = new CourierService(
                courierRepository,
                deliveryQueryRepository,
                deliveryFulfillment,
                orderFulfillmentTransitions,
                eventPublisher);
    }

    /** 资料查询必须返回当前车型、听单状态及在途配送单数量。 */
    @Test
    void returnsProfileWithActiveDeliveryCount() {
        when(courierRepository.findById(3L)).thenReturn(Optional.of(courier(3L, VehicleType.EBIKE, true)));
        when(deliveryQueryRepository.countActiveDeliveries(3L)).thenReturn(1L);

        CourierProfileView profile = courierService.getProfile(3L);

        assertEquals(3L, profile.userId());
        assertEquals(VehicleType.EBIKE, profile.vehicleType());
        assertTrue(profile.isAvailable());
        assertEquals(1L, profile.activeOrderCount());
    }

    /** 合法部分更新必须锁定骑手行后同时写入车型与听单状态。 */
    @Test
    void updatesVehicleAndAvailabilityInOneLockedOperation() {
        when(courierRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(courier(4L, VehicleType.BICYCLE, false)));
        when(deliveryQueryRepository.countActiveDeliveries(4L)).thenReturn(0L);
        when(courierRepository.update(4L, VehicleType.MOTORCYCLE, true))
                .thenReturn(Optional.of(courier(4L, VehicleType.MOTORCYCLE, true)));

        CourierProfileView updated = courierService.updateProfile(4L, new CourierUpdateRequest("MOTORCYCLE", true));

        assertEquals(VehicleType.MOTORCYCLE, updated.vehicleType());
        assertTrue(updated.isAvailable());
        verify(courierRepository).findByIdForUpdate(4L);
        verify(courierRepository).update(4L, VehicleType.MOTORCYCLE, true);
    }

    /** 有未送达在途单时必须拒绝切换休息，且不得更新骑手资料。 */
    @Test
    void rejectsRestWhenActiveDeliveriesRemain() {
        when(courierRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(courier(3L, VehicleType.EBIKE, true)));
        when(deliveryQueryRepository.countActiveDeliveries(3L)).thenReturn(1L);

        CourierException exception = assertThrows(
                CourierException.class, () -> courierService.updateProfile(3L, new CourierUpdateRequest(null, false)));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verify(courierRepository, never()).update(3L, VehicleType.EBIKE, false);
    }

    /** 非法车型必须在锁定骑手行前返回 400。 */
    @Test
    void rejectsUnknownVehicleTypeBeforeRepositoryAccess() {
        CourierException exception = assertThrows(
                CourierException.class,
                () -> courierService.updateProfile(3L, new CourierUpdateRequest("SCOOTER", true)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(courierRepository, deliveryQueryRepository, deliveryFulfillment);
    }

    /** 听单中的骑手抢单成功必须发布 CLAIMED 信号并返回最新配送状态。 */
    @Test
    void claimsAvailableDeliveryAndPublishesPoolSignal() {
        DeliveryState claimed = deliveryState(1010L, OrderStatus.READY, 3L, NOW, null, null);
        when(courierRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(courier(3L, VehicleType.EBIKE, true)));
        when(deliveryFulfillment.claim(1010L, 3L)).thenReturn(true);
        when(deliveryQueryRepository.findOrderStoreId(1010L)).thenReturn(Optional.of(1L));
        when(deliveryFulfillment.findDeliveryState(1010L)).thenReturn(Optional.of(claimed));

        DeliveryState result = courierService.claimDelivery(3L, 1010L);

        assertEquals(claimed, result);
        assertEquals(1, eventPublisher.events().size());
        DeliveryPoolChangedEvent event = assertInstanceOf(
                DeliveryPoolChangedEvent.class, eventPublisher.events().getFirst());
        assertEquals(1010L, event.orderId());
        assertEquals(1L, event.storeId());
        assertEquals("CLAIMED", event.action());
    }

    /** 休息中的骑手不得抢单，抢单端口不得被调用。 */
    @Test
    void rejectsClaimWhenCourierIsResting() {
        when(courierRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(courier(4L, VehicleType.BICYCLE, false)));

        CourierException exception =
                assertThrows(CourierException.class, () -> courierService.claimDelivery(4L, 1010L));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verifyNoInteractions(deliveryFulfillment, orderFulfillmentTransitions);
        assertTrue(eventPublisher.events().isEmpty());
    }

    /** 抢单失败且配送记录不存在时返回 404，不得发布事件。 */
    @Test
    void reportsNotFoundWhenClaimTargetDoesNotExist() {
        when(courierRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(courier(3L, VehicleType.EBIKE, true)));
        when(deliveryFulfillment.claim(9999L, 3L)).thenReturn(false);
        when(deliveryFulfillment.deliveryExists(9999L)).thenReturn(false);

        CourierException exception =
                assertThrows(CourierException.class, () -> courierService.claimDelivery(3L, 9999L));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        assertEquals(40400, exception.code());
        verify(deliveryQueryRepository, never()).findOrderStoreId(9999L);
        assertTrue(eventPublisher.events().isEmpty());
    }

    /** 抢单被其他骑手抢先时必须返回 409，且不暴露对方身份。 */
    @Test
    void reportsConflictWhenClaimLosesRace() {
        when(courierRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(courier(3L, VehicleType.EBIKE, true)));
        when(deliveryFulfillment.claim(1010L, 3L)).thenReturn(false);
        when(deliveryFulfillment.deliveryExists(1010L)).thenReturn(true);

        CourierException exception =
                assertThrows(CourierException.class, () -> courierService.claimDelivery(3L, 1010L));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verify(deliveryQueryRepository, never()).findOrderStoreId(1010L);
        assertTrue(eventPublisher.events().isEmpty());
    }

    /** 到店取餐必须在同一次服务调用中推进配送和订单状态并发布 DELIVERING。 */
    @Test
    void picksUpOwnedDeliveryAndPublishesDeliveringEvent() {
        DeliveryState pickedUp = deliveryState(1010L, OrderStatus.DELIVERING, 3L, NOW.minusSeconds(60), NOW, null);
        when(courierRepository.findById(3L)).thenReturn(Optional.of(courier(3L, VehicleType.EBIKE, true)));
        when(deliveryFulfillment.markPickedUp(1010L, 3L)).thenReturn(true);
        when(deliveryQueryRepository.findOrderStoreId(1010L)).thenReturn(Optional.of(1L));
        when(orderFulfillmentTransitions.startDelivery(1010L)).thenReturn(true);
        when(deliveryFulfillment.findDeliveryState(1010L)).thenReturn(Optional.of(pickedUp));

        DeliveryState result = courierService.pickupDelivery(3L, 1010L);

        assertEquals(pickedUp, result);
        verify(orderFulfillmentTransitions).startDelivery(1010L);
        OrderStatusChangedEvent event = assertInstanceOf(
                OrderStatusChangedEvent.class, eventPublisher.events().getFirst());
        assertEquals("DELIVERING", event.status());
    }

    /** 确认送达必须推进订单到 DELIVERED 并发布对应状态事件。 */
    @Test
    void deliversOwnedDeliveryAndPublishesDeliveredEvent() {
        DeliveryState delivered =
                deliveryState(1010L, OrderStatus.DELIVERED, 3L, NOW.minusSeconds(120), NOW.minusSeconds(60), NOW);
        when(courierRepository.findById(3L)).thenReturn(Optional.of(courier(3L, VehicleType.EBIKE, true)));
        when(deliveryFulfillment.markDelivered(1010L, 3L)).thenReturn(true);
        when(deliveryQueryRepository.findOrderStoreId(1010L)).thenReturn(Optional.of(1L));
        when(orderFulfillmentTransitions.completeDelivery(1010L)).thenReturn(true);
        when(deliveryFulfillment.findDeliveryState(1010L)).thenReturn(Optional.of(delivered));

        DeliveryState result = courierService.deliverDelivery(3L, 1010L);

        assertEquals(delivered, result);
        verify(orderFulfillmentTransitions).completeDelivery(1010L);
        OrderStatusChangedEvent event = assertInstanceOf(
                OrderStatusChangedEvent.class, eventPublisher.events().getFirst());
        assertEquals("DELIVERED", event.status());
    }

    /** 配送时间已写入但订单状态流转失败时必须抛出冲突，让外层事务整体回滚。 */
    @Test
    void reportsConflictWithoutPublishingWhenPickupOrderTransitionFails() {
        when(courierRepository.findById(3L)).thenReturn(Optional.of(courier(3L, VehicleType.EBIKE, true)));
        when(deliveryFulfillment.markPickedUp(1010L, 3L)).thenReturn(true);
        when(deliveryQueryRepository.findOrderStoreId(1010L)).thenReturn(Optional.of(1L));
        when(orderFulfillmentTransitions.startDelivery(1010L)).thenReturn(false);

        CourierException exception =
                assertThrows(CourierException.class, () -> courierService.pickupDelivery(3L, 1010L));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertTrue(eventPublisher.events().isEmpty());
    }

    /** 非本人或状态不符的送达操作返回 409，且不推进订单或发布事件。 */
    @Test
    void rejectsDeliveryWhenOwnershipOrStatusDoesNotMatch() {
        when(courierRepository.findById(3L)).thenReturn(Optional.of(courier(3L, VehicleType.EBIKE, true)));
        when(deliveryFulfillment.markDelivered(1011L, 3L)).thenReturn(false);
        when(deliveryFulfillment.deliveryExists(1011L)).thenReturn(true);

        CourierException exception =
                assertThrows(CourierException.class, () -> courierService.deliverDelivery(3L, 1011L));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        verifyNoInteractions(orderFulfillmentTransitions);
        assertTrue(eventPublisher.events().isEmpty());
    }

    private static Courier courier(long userId, VehicleType vehicleType, boolean isAvailable) {
        return new Courier(userId, vehicleType, isAvailable, NOW.minusSeconds(3600), NOW.minusSeconds(60));
    }

    private static DeliveryState deliveryState(
            long orderId,
            OrderStatus status,
            Long courierId,
            Instant assignedAt,
            Instant pickedUpAt,
            Instant deliveredAt) {
        return new DeliveryState(orderId, status, courierId, assignedAt, pickedUpAt, deliveredAt, NOW);
    }

    private static final class RecordingEventPublisher implements ApplicationEventPublisher {

        private final List<Object> events = new ArrayList<>();

        @Override
        public void publishEvent(Object event) {
            events.add(event);
        }

        private List<Object> events() {
            return events;
        }
    }
}
