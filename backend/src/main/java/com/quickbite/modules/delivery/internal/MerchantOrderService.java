package com.quickbite.modules.delivery.internal;

import com.quickbite.modules.delivery.DeliveryPoolAction;
import com.quickbite.modules.delivery.DeliveryPoolChangedEvent;
import com.quickbite.modules.order.OrderFulfillmentTransitions;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.OrderStatusChangedEvent;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商家订单工作台查询、接单备餐与出餐建配送单事务服务。
 */
@Service
public class MerchantOrderService {

    private static final Set<OrderStatus> MERCHANT_STATUSES = Set.of(
            OrderStatus.PAID, OrderStatus.PREPARING, OrderStatus.READY, OrderStatus.DELIVERING, OrderStatus.DELIVERED);

    private final OrderFulfillmentTransitions orderTransitions;
    private final MerchantOrderRepository merchantOrderRepository;
    private final DeliveryRepository deliveryRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 构造商家订单工作台服务。
     *
     * @param orderTransitions 订单履约状态条件流转端口
     * @param merchantOrderRepository 商家订单只读快照仓储
     * @param deliveryRepository 配送任务仓储
     * @param eventPublisher 领域事件发布器
     */
    public MerchantOrderService(
            OrderFulfillmentTransitions orderTransitions,
            MerchantOrderRepository merchantOrderRepository,
            DeliveryRepository deliveryRepository,
            ApplicationEventPublisher eventPublisher) {
        this.orderTransitions = orderTransitions;
        this.merchantOrderRepository = merchantOrderRepository;
        this.deliveryRepository = deliveryRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 查询指定门店的已付款及后续履约状态订单。
     *
     * @param storeId 门店 ID
     * @param statusText 可选状态筛选
     * @return 商家订单快照
     */
    public List<MerchantOrderView> listOrders(long storeId, String statusText) {
        requirePositiveId(storeId, "storeId");
        return merchantOrderRepository.listByStore(storeId, parseStatusFilter(statusText));
    }

    /**
     * 查询指定门店下的一张商家可见订单。
     *
     * @param storeId 门店 ID
     * @param orderId 订单 ID
     * @return 商家订单快照
     */
    public MerchantOrderView getOrder(long storeId, long orderId) {
        requirePositiveId(storeId, "storeId");
        requirePositiveId(orderId, "orderId");
        return merchantOrderRepository
                .findByStoreAndOrder(storeId, orderId)
                .orElseThrow(() -> MerchantOrderException.notFound("Order not found."));
    }

    /**
     * 接单备餐：条件推进 {@code PAID -> PREPARING}，并在当前事务中发布状态事件。
     *
     * @param storeId 门店 ID
     * @param orderId 订单 ID
     * @return 更新后的订单快照
     */
    @Transactional
    public MerchantOrderView acceptOrder(long storeId, long orderId) {
        requirePositiveId(storeId, "storeId");
        requirePositiveId(orderId, "orderId");
        if (!orderTransitions.acceptOrder(storeId, orderId)) {
            ensureOrderExists(storeId, orderId);
            throw MerchantOrderException.conflict("Order is not awaiting merchant acceptance.");
        }
        eventPublisher.publishEvent(
                new OrderStatusChangedEvent(orderId, storeId, OrderStatus.PREPARING.name(), Instant.now()));
        return getOrder(storeId, orderId);
    }

    /**
     * 标记出餐：条件推进 {@code PREPARING -> READY}，在同一事务创建唯一配送单并发布事件。
     *
     * @param storeId 门店 ID
     * @param orderId 订单 ID
     * @return 更新后的订单快照
     */
    @Transactional
    public MerchantOrderView readyOrder(long storeId, long orderId) {
        requirePositiveId(storeId, "storeId");
        requirePositiveId(orderId, "orderId");
        if (!orderTransitions.markReady(storeId, orderId)) {
            ensureOrderExists(storeId, orderId);
            throw MerchantOrderException.conflict("Order is not awaiting dispatch creation.");
        }
        deliveryRepository.create(orderId);

        Instant occurredAt = Instant.now();
        eventPublisher.publishEvent(
                new OrderStatusChangedEvent(orderId, storeId, OrderStatus.READY.name(), occurredAt));
        eventPublisher.publishEvent(
                new DeliveryPoolChangedEvent(orderId, storeId, DeliveryPoolAction.CREATED.name(), occurredAt));
        return getOrder(storeId, orderId);
    }

    private void ensureOrderExists(long storeId, long orderId) {
        if (!orderTransitions.orderExists(storeId, orderId)) {
            throw MerchantOrderException.notFound("Order not found.");
        }
    }

    private static OrderStatus parseStatusFilter(String statusText) {
        if (statusText == null || statusText.isBlank()) {
            return null;
        }
        try {
            OrderStatus status = OrderStatus.valueOf(statusText.trim().toUpperCase(Locale.ROOT));
            if (!MERCHANT_STATUSES.contains(status)) {
                throw MerchantOrderException.badRequest("Unsupported merchant order status filter.");
            }
            return status;
        } catch (IllegalArgumentException exception) {
            throw MerchantOrderException.badRequest("Invalid merchant order status filter.");
        }
    }

    private static void requirePositiveId(long value, String parameterName) {
        if (value <= 0) {
            throw MerchantOrderException.badRequest("Invalid " + parameterName + ".");
        }
    }
}
