package com.quickbite.modules.order.internal;

import com.quickbite.modules.cart.CartCheckoutItem;
import com.quickbite.modules.cart.CartCheckoutPort;
import com.quickbite.modules.cart.CartCheckoutSnapshot;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.OrderStatusChangedEvent;
import com.quickbite.modules.order.PaymentMethod;
import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 当前顾客订单列表查询服务。
 */
@Service
public class CustomerOrderService {

    private final CustomerOrderRepository customerOrderRepository;
    private final CartCheckoutPort cartCheckoutPort;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * @param customerOrderRepository 顾客订单只读查询仓储
     * @param cartCheckoutPort 购物车锁单端口
     * @param eventPublisher Spring 领域事件发布器
     */
    public CustomerOrderService(
            CustomerOrderRepository customerOrderRepository,
            CartCheckoutPort cartCheckoutPort,
            ApplicationEventPublisher eventPublisher) {
        this.customerOrderRepository = customerOrderRepository;
        this.cartCheckoutPort = cartCheckoutPort;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 查询当前顾客账号下全部订单，按最新下单优先返回。
     *
     * @param userId 当前顾客用户 ID
     * @return 顾客订单摘要列表
     */
    @Transactional(readOnly = true)
    public List<CustomerOrderSummaryView> listOrders(long userId) {
        if (userId <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, 40000, "Invalid userId.");
        }
        return customerOrderRepository.listByUser(userId);
    }

    /**
     * 读取结算确认页所需的本店购物车、金额汇总与顾客收货地址。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 结算确认页只读快照
     */
    @Transactional(readOnly = true)
    public CheckoutPreviewView getCheckoutPreview(long userId, long storeId) {
        requirePositive(userId, "userId");
        requirePositive(storeId, "storeId");
        CustomerOrderRepository.CheckoutStoreRow store = customerOrderRepository
                .findStoreForCheckout(storeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Store not found."));

        List<CheckoutPreviewView.CheckoutItem> items = customerOrderRepository.listCheckoutItems(userId, storeId);
        int totalQuantity = 0;
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        boolean hasUnavailableItems = false;
        for (CheckoutPreviewView.CheckoutItem item : items) {
            totalQuantity += item.quantity();
            totalAmount = totalAmount.add(item.lineTotal());
            hasUnavailableItems = hasUnavailableItems || !item.isAvailable();
        }

        List<CheckoutPreviewView.CheckoutAddress> addresses = customerOrderRepository.listCheckoutAddresses(userId);
        Long defaultAddressId = addresses.stream()
                .filter(CheckoutPreviewView.CheckoutAddress::isDefault)
                .map(CheckoutPreviewView.CheckoutAddress::addressId)
                .findFirst()
                .orElse(addresses.isEmpty() ? null : addresses.getFirst().addressId());

        return new CheckoutPreviewView(
                store.storeId(),
                store.name(),
                store.isOpen(),
                store.city(),
                store.address(),
                store.openingHours(),
                items,
                totalQuantity,
                totalAmount,
                hasUnavailableItems,
                addresses,
                defaultAddressId);
    }

    /**
     * 查询当前顾客拥有的订单详情与成交明细。
     *
     * @param userId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @return 订单详情
     */
    @Transactional(readOnly = true)
    public CustomerOrderDetailView getOrder(long userId, long orderId) {
        requirePositive(userId, "userId");
        requirePositive(orderId, "orderId");
        CustomerOrderRepository.OrderHeaderRow header = requireOwnedHeader(userId, orderId);
        return toDetail(header);
    }

    /**
     * 锁定当前门店购物车并创建待付款订单快照。
     *
     * @param userId 当前顾客用户 ID
     * @param request 锁单请求
     * @return 新创建的待付款订单
     */
    @Transactional
    public CustomerOrderDetailView createOrder(long userId, CreateOrderRequest request) {
        requirePositive(userId, "userId");
        if (request == null || request.storeId() == null || request.addressId() == null) {
            throw badRequest("storeId and addressId are required.");
        }
        long storeId = requirePositive(request.storeId(), "storeId");
        long addressId = requirePositive(request.addressId(), "addressId");
        String remark = normalizeRemark(request.remark());

        CustomerOrderRepository.OwnedAddressRow address = customerOrderRepository
                .findOwnedAddress(userId, addressId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Address not found."));
        CartCheckoutSnapshot cart = cartCheckoutPort.lockForCheckout(userId, storeId);
        if (!cart.storeOpen()) {
            throw conflict("Store is closed.");
        }
        if (cart.items().isEmpty()) {
            throw conflict("Cart is empty.");
        }
        if (cart.items().stream().anyMatch(item -> !item.available())) {
            throw conflict("Cart contains an unavailable item.");
        }

        BigDecimal totalAmount = cart.items().stream()
                .map(CustomerOrderService::lineTotal)
                .reduce(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY), BigDecimal::add);
        String deliveryAddress = address.addressLine() + ", " + address.city();
        long orderId = customerOrderRepository.insertOrder(
                userId,
                storeId,
                addressId,
                address.recipientName(),
                address.recipientPhone(),
                deliveryAddress,
                remark,
                totalAmount);
        for (CartCheckoutItem item : cart.items()) {
            customerOrderRepository.insertOrderItem(
                    orderId, item.itemId(), item.itemName(), item.unitPrice(), item.quantity());
        }
        cartCheckoutPort.removeLockedItems(
                userId, cart.items().stream().map(CartCheckoutItem::cartItemId).toList());
        return toDetail(requireOwnedHeader(userId, orderId));
    }

    /**
     * 通过条件更新完成当前顾客待付款订单的模拟支付并发布状态事件。
     *
     * @param userId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @param request 支付请求
     * @return 已付款订单
     */
    @Transactional
    public CustomerOrderDetailView payOrder(long userId, long orderId, PayOrderRequest request) {
        requirePositive(userId, "userId");
        requirePositive(orderId, "orderId");
        PaymentMethod paymentMethod = parsePaymentMethod(request == null ? null : request.paymentMethod());
        int updated = customerOrderRepository.markPaid(userId, orderId, paymentMethod.name());
        if (updated != 1) {
            throw transitionConflict(userId, orderId, "Order is not awaiting payment.");
        }
        CustomerOrderRepository.OrderHeaderRow header = requireOwnedHeader(userId, orderId);
        eventPublisher.publishEvent(
                new OrderStatusChangedEvent(orderId, header.storeId(), OrderStatus.PAID.name(), Instant.now()));
        return toDetail(header);
    }

    /**
     * 通过条件更新取消当前顾客待付款订单并发布状态事件。
     *
     * @param userId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @return 已取消订单
     */
    @Transactional
    public CustomerOrderDetailView cancelOrder(long userId, long orderId) {
        requirePositive(userId, "userId");
        requirePositive(orderId, "orderId");
        int updated = customerOrderRepository.markCancelled(userId, orderId);
        if (updated != 1) {
            throw transitionConflict(userId, orderId, "Only unpaid orders can be cancelled.");
        }
        CustomerOrderRepository.OrderHeaderRow header = requireOwnedHeader(userId, orderId);
        eventPublisher.publishEvent(
                new OrderStatusChangedEvent(orderId, header.storeId(), OrderStatus.CANCELLED.name(), Instant.now()));
        return toDetail(header);
    }

    private CustomerOrderRepository.OrderHeaderRow requireOwnedHeader(long userId, long orderId) {
        CustomerOrderRepository.OrderHeaderRow header = customerOrderRepository
                .findHeader(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Order not found."));
        if (header.ownerUserId() != userId) {
            throw new ApiException(HttpStatus.FORBIDDEN, 40300, "Order access denied.");
        }
        return header;
    }

    private CustomerOrderDetailView toDetail(CustomerOrderRepository.OrderHeaderRow header) {
        return new CustomerOrderDetailView(
                header.orderId(),
                header.storeId(),
                header.storeName(),
                header.status(),
                header.contactName(),
                header.contactPhone(),
                header.deliveryAddress(),
                header.remark(),
                header.totalAmount(),
                header.paymentMethod(),
                header.paidAt(),
                header.createdAt(),
                header.updatedAt(),
                customerOrderRepository.listItems(header.orderId()));
    }

    private ApiException transitionConflict(long userId, long orderId, String conflictMessage) {
        CustomerOrderRepository.OrderHeaderRow header = customerOrderRepository
                .findHeader(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Order not found."));
        if (header.ownerUserId() != userId) {
            return new ApiException(HttpStatus.FORBIDDEN, 40300, "Order access denied.");
        }
        return conflict(conflictMessage);
    }

    private static PaymentMethod parsePaymentMethod(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw badRequest("Invalid paymentMethod.");
        }
        try {
            return PaymentMethod.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw badRequest("Invalid paymentMethod.");
        }
    }

    private static String normalizeRemark(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 255) {
            throw badRequest("Invalid remark.");
        }
        return trimmed;
    }

    private static BigDecimal lineTotal(CartCheckoutItem item) {
        return item.unitPrice().multiply(BigDecimal.valueOf(item.quantity())).setScale(2, RoundingMode.UNNECESSARY);
    }

    private static long requirePositive(Long value, String fieldName) {
        if (value == null || value <= 0) {
            throw badRequest("Invalid " + fieldName + ".");
        }
        return value;
    }

    private static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    private static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, 40900, message);
    }
}
