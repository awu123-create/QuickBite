package com.quickbite.modules.delivery.internal;

import com.quickbite.platform.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 顾客订单履约追踪只读服务，负责订单所有权校验。
 */
@Service
public class OrderTrackingService {

    private final OrderTrackingRepository orderTrackingRepository;

    /**
     * @param orderTrackingRepository 顾客订单追踪只读仓储
     */
    public OrderTrackingService(OrderTrackingRepository orderTrackingRepository) {
        this.orderTrackingRepository = orderTrackingRepository;
    }

    /**
     * 查询当前顾客拥有的订单履约快照。
     *
     * @param userId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @return 履约追踪快照
     */
    @Transactional(readOnly = true)
    public TrackingSnapshotView getTracking(long userId, long orderId) {
        requirePositiveId(userId, "userId");
        requirePositiveId(orderId, "orderId");
        OrderTrackingRepository.OwnedTrackingRecord record = orderTrackingRepository
                .findByOrderId(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Order not found."));
        if (record.ownerUserId() != userId) {
            throw new ApiException(HttpStatus.FORBIDDEN, 40300, "Order access denied.");
        }
        return record.snapshot();
    }

    private static void requirePositiveId(long value, String parameterName) {
        if (value <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, 40000, "Invalid " + parameterName + ".");
        }
    }
}
