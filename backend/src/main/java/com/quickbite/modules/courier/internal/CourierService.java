package com.quickbite.modules.courier.internal;

import com.quickbite.modules.courier.VehicleType;
import com.quickbite.modules.delivery.DeliveryFulfillment;
import com.quickbite.modules.delivery.DeliveryPoolAction;
import com.quickbite.modules.delivery.DeliveryPoolChangedEvent;
import com.quickbite.modules.delivery.DeliveryState;
import com.quickbite.modules.order.OrderFulfillmentTransitions;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.OrderStatusChangedEvent;
import java.time.Instant;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 骑手资料、听单状态、待抢配送池、原子抢单与取送履约事务服务。
 */
@Service
public class CourierService {

    private final CourierRepository courierRepository;
    private final CourierDeliveryQueryRepository deliveryQueryRepository;
    private final DeliveryFulfillment deliveryFulfillment;
    private final OrderFulfillmentTransitions orderFulfillmentTransitions;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 构造骑手履约服务。
     *
     * @param courierRepository 骑手表持久化仓储
     * @param deliveryQueryRepository 骑手工作台只读聚合查询
     * @param deliveryFulfillment 配送履约状态写端口
     * @param orderFulfillmentTransitions 订单履约状态条件流转端口
     * @param eventPublisher 领域事件发布器
     */
    public CourierService(
            CourierRepository courierRepository,
            CourierDeliveryQueryRepository deliveryQueryRepository,
            DeliveryFulfillment deliveryFulfillment,
            OrderFulfillmentTransitions orderFulfillmentTransitions,
            ApplicationEventPublisher eventPublisher) {
        this.courierRepository = courierRepository;
        this.deliveryQueryRepository = deliveryQueryRepository;
        this.deliveryFulfillment = deliveryFulfillment;
        this.orderFulfillmentTransitions = orderFulfillmentTransitions;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 查询当前骑手资料与在途单数量。
     *
     * @param userId 当前骑手用户 ID
     * @return 骑手资料快照
     */
    @Transactional(readOnly = true)
    public CourierProfileView getProfile(long userId) {
        requirePositiveId(userId, "userId");
        Courier courier = courierRepository
                .findById(userId)
                .orElseThrow(() -> CourierException.forbidden("Courier profile is unavailable."));
        return toProfileView(courier, deliveryQueryRepository.countActiveDeliveries(userId));
    }

    /**
     * 同一事务内修改车型与听单状态；存在未送达在途单时禁止切换为休息。
     *
     * @param userId 当前骑手用户 ID
     * @param request 可选字段更新请求
     * @return 更新后的骑手资料
     */
    @Transactional
    public CourierProfileView updateProfile(long userId, CourierUpdateRequest request) {
        requirePositiveId(userId, "userId");
        if (request == null) {
            throw CourierException.badRequest("Courier update request is required.");
        }
        VehicleType requestedVehicleType = parseVehicleType(request.vehicleType());
        Courier current = courierRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() -> CourierException.forbidden("Courier profile is unavailable."));
        VehicleType nextVehicleType = requestedVehicleType == null ? current.vehicleType() : requestedVehicleType;
        boolean nextAvailable = request.isAvailable() == null ? current.isAvailable() : request.isAvailable();

        long activeOrderCount = deliveryQueryRepository.countActiveDeliveries(userId);
        if (!nextAvailable && activeOrderCount > 0) {
            throw CourierException.conflict("Cannot rest while active deliveries remain.");
        }

        Courier updated = courierRepository
                .update(userId, nextVehicleType, nextAvailable)
                .orElseThrow(() -> CourierException.forbidden("Courier profile is unavailable."));
        return toProfileView(updated, activeOrderCount);
    }

    /**
     * 查询当前骑手可用的待抢配送池快照。
     *
     * @param userId 当前骑手用户 ID
     * @return 待抢配送池列表
     */
    @Transactional(readOnly = true)
    public List<DeliveryPoolItemView> getDeliveryPool(long userId) {
        requireCourier(userId);
        return deliveryQueryRepository.listDeliveryPool();
    }

    /**
     * 查询当前骑手已分配及已完成的订单。
     *
     * @param userId 当前骑手用户 ID
     * @return 骑手订单列表
     */
    @Transactional(readOnly = true)
    public List<CourierOrderView> listOrders(long userId) {
        requireCourier(userId);
        return deliveryQueryRepository.listOrders(userId);
    }

    /**
     * 使用骑手行锁与配送条件更新原子抢单，并在事务内发布待抢池变更事件。
     *
     * @param userId 当前骑手用户 ID
     * @param orderId 订单 ID
     * @return 抢单成功后的配送状态
     */
    @Transactional
    public DeliveryState claimDelivery(long userId, long orderId) {
        requirePositiveId(userId, "userId");
        requirePositiveId(orderId, "orderId");
        Courier courier = courierRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() -> CourierException.forbidden("Courier profile is unavailable."));
        if (!courier.isAvailable()) {
            throw CourierException.conflict("Courier is currently resting.");
        }

        if (!deliveryFulfillment.claim(orderId, userId)) {
            throw deliveryConflict(orderId, "Delivery is no longer available to claim.");
        }
        long storeId = requireOrderStoreId(orderId);
        eventPublisher.publishEvent(
                new DeliveryPoolChangedEvent(orderId, storeId, DeliveryPoolAction.CLAIMED.name(), Instant.now()));
        return requireDeliveryState(orderId);
    }

    /**
     * 到店取餐：在同一事务内写入取餐时间并推进订单 {@code READY -> DELIVERING}。
     *
     * @param userId 当前骑手用户 ID
     * @param orderId 订单 ID
     * @return 取餐后的配送状态
     */
    @Transactional
    public DeliveryState pickupDelivery(long userId, long orderId) {
        requirePositiveId(userId, "userId");
        requirePositiveId(orderId, "orderId");
        requireCourier(userId);

        if (!deliveryFulfillment.markPickedUp(orderId, userId)) {
            throw deliveryConflict(orderId, "Delivery cannot be picked up in its current state.");
        }
        long storeId = requireOrderStoreId(orderId);
        if (!orderFulfillmentTransitions.startDelivery(orderId)) {
            throw CourierException.conflict("Order state changed during pickup.");
        }
        eventPublisher.publishEvent(
                new OrderStatusChangedEvent(orderId, storeId, OrderStatus.DELIVERING.name(), Instant.now()));
        return requireDeliveryState(orderId);
    }

    /**
     * 确认送达：在同一事务内写入送达时间并推进订单 {@code DELIVERING -> DELIVERED}。
     *
     * @param userId 当前骑手用户 ID
     * @param orderId 订单 ID
     * @return 送达后的配送状态
     */
    @Transactional
    public DeliveryState deliverDelivery(long userId, long orderId) {
        requirePositiveId(userId, "userId");
        requirePositiveId(orderId, "orderId");
        requireCourier(userId);

        if (!deliveryFulfillment.markDelivered(orderId, userId)) {
            throw deliveryConflict(orderId, "Delivery cannot be completed in its current state.");
        }
        long storeId = requireOrderStoreId(orderId);
        if (!orderFulfillmentTransitions.completeDelivery(orderId)) {
            throw CourierException.conflict("Order state changed during delivery confirmation.");
        }
        eventPublisher.publishEvent(
                new OrderStatusChangedEvent(orderId, storeId, OrderStatus.DELIVERED.name(), Instant.now()));
        return requireDeliveryState(orderId);
    }

    private Courier requireCourier(long userId) {
        requirePositiveId(userId, "userId");
        return courierRepository
                .findById(userId)
                .orElseThrow(() -> CourierException.forbidden("Courier profile is unavailable."));
    }

    private long requireOrderStoreId(long orderId) {
        return deliveryQueryRepository
                .findOrderStoreId(orderId)
                .orElseThrow(() -> CourierException.notFound("Order not found."));
    }

    private DeliveryState requireDeliveryState(long orderId) {
        return deliveryFulfillment
                .findDeliveryState(orderId)
                .orElseThrow(() -> CourierException.notFound("Delivery not found."));
    }

    private CourierException deliveryConflict(long orderId, String message) {
        if (!deliveryFulfillment.deliveryExists(orderId)) {
            return CourierException.notFound("Delivery not found.");
        }
        return CourierException.conflict(message);
    }

    private static VehicleType parseVehicleType(String vehicleType) {
        if (vehicleType == null) {
            return null;
        }
        try {
            return VehicleType.valueOf(vehicleType);
        } catch (IllegalArgumentException exception) {
            throw CourierException.badRequest("Unsupported vehicle type.");
        }
    }

    private static CourierProfileView toProfileView(Courier courier, long activeOrderCount) {
        return new CourierProfileView(
                courier.userId(),
                courier.vehicleType(),
                courier.isAvailable(),
                activeOrderCount,
                courier.createdAt(),
                courier.updatedAt());
    }

    private static void requirePositiveId(long value, String parameterName) {
        if (value <= 0) {
            throw CourierException.badRequest("Invalid " + parameterName + ".");
        }
    }
}
