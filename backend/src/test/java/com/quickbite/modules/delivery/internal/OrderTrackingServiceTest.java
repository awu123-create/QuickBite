/*
 * 测试数据：
 * - 订单 1003 属于顾客 1，状态 DELIVERED，取餐门店为 QuickBite Central Kitchen，
 *   门店地址为 Shanghai / 18 People Road, Huangpu，收货地址为 16 Century Avenue, Building 3, Shanghai。
 * - 门店坐标为 31.2335/121.4752，订单收货快照坐标为 31.2350/121.5055。
 * - 配送时间戳分别为 assignedAt、pickedUpAt、deliveredAt；评价尚未提交。
 * - 订单所有者校验分别使用正确顾客 1、其他顾客 2 与不存在的订单 9999。
 *
 * 期望结果：
 * - 订单所有者可读取完整追踪快照，并收到门店与收货位置信息。
 * - 其他顾客访问返回 403，订单不存在返回 404，非法订单 ID 返回 400。
 * - 参数非法时不访问只读仓储；共运行 4 个测试，期望 4 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 为 OrderTrackingRepository 提供订单所有者与追踪快照。
 * 2. 调用 OrderTrackingService，断言返回值以及 ApiException 的 HTTP 状态与错误码。
 * 3. 纯单元测试，不启动 Spring 上下文，不连接 MySQL。
 */
package com.quickbite.modules.delivery.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * 验证顾客订单追踪快照的归属校验与位置字段映射。
 */
@ExtendWith(MockitoExtension.class)
class OrderTrackingServiceTest {

    private static final Instant ASSIGNED_AT = Instant.parse("2026-12-25T02:40:00Z");
    private static final Instant PICKED_UP_AT = Instant.parse("2026-12-25T02:48:00Z");
    private static final Instant DELIVERED_AT = Instant.parse("2026-12-25T03:05:00Z");

    @Mock
    private OrderTrackingRepository orderTrackingRepository;

    private OrderTrackingService orderTrackingService;

    /** 初始化使用替身仓储的顾客追踪服务。 */
    @BeforeEach
    void setUp() {
        orderTrackingService = new OrderTrackingService(orderTrackingRepository);
    }

    /** 订单所有者必须获得包含取餐与收货位置信息的追踪快照。 */
    @Test
    void returnsLocationAwareSnapshotForOwner() {
        TrackingSnapshotView snapshot = deliveredSnapshot();
        when(orderTrackingRepository.findByOrderId(1003L))
                .thenReturn(Optional.of(new OrderTrackingRepository.OwnedTrackingRecord(1L, snapshot)));

        TrackingSnapshotView result = orderTrackingService.getTracking(1L, 1003L);

        assertEquals(1003L, result.orderId());
        assertEquals("QuickBite Central Kitchen", result.storeName());
        assertEquals("Shanghai", result.storeCity());
        assertEquals("18 People Road, Huangpu", result.storeAddress());
        assertEquals(new BigDecimal("31.2335000"), result.storeLatitude());
        assertEquals(new BigDecimal("121.4752000"), result.storeLongitude());
        assertEquals("16 Century Avenue, Building 3, Shanghai", result.deliveryAddress());
        assertEquals(new BigDecimal("31.2350000"), result.deliveryLatitude());
        assertEquals(new BigDecimal("121.5055000"), result.deliveryLongitude());
        assertTrue(result.canReview());
        assertFalse(result.reviewSubmitted());
    }

    /** 其他顾客不能读取不属于自己的订单追踪快照。 */
    @Test
    void rejectsOrderOwnedByAnotherCustomer() {
        when(orderTrackingRepository.findByOrderId(1003L))
                .thenReturn(Optional.of(new OrderTrackingRepository.OwnedTrackingRecord(1L, deliveredSnapshot())));

        ApiException exception = assertThrows(ApiException.class, () -> orderTrackingService.getTracking(2L, 1003L));

        assertEquals(HttpStatus.FORBIDDEN, exception.status());
        assertEquals(40300, exception.code());
    }

    /** 订单不存在时必须返回 404。 */
    @Test
    void reportsNotFoundForMissingOrder() {
        when(orderTrackingRepository.findByOrderId(9999L)).thenReturn(Optional.empty());

        ApiException exception = assertThrows(ApiException.class, () -> orderTrackingService.getTracking(1L, 9999L));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        assertEquals(40400, exception.code());
    }

    /** 非法订单 ID 必须在访问仓储前返回 400。 */
    @Test
    void rejectsInvalidOrderIdBeforeQuery() {
        ApiException exception = assertThrows(ApiException.class, () -> orderTrackingService.getTracking(1L, 0L));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(orderTrackingRepository);
    }

    private static TrackingSnapshotView deliveredSnapshot() {
        return new TrackingSnapshotView(
                1003L,
                1L,
                OrderStatus.DELIVERED,
                "QuickBite Central Kitchen",
                "Shanghai",
                "18 People Road, Huangpu",
                new BigDecimal("31.2335000"),
                new BigDecimal("121.4752000"),
                "16 Century Avenue, Building 3, Shanghai",
                new BigDecimal("31.2350000"),
                new BigDecimal("121.5055000"),
                ASSIGNED_AT,
                PICKED_UP_AT,
                DELIVERED_AT,
                true,
                false);
    }
}
