/*
 * 测试数据：
 * - V4 种子：订单 1003 属于顾客 1，状态为 DELIVERED，门店 1 位于 Shanghai /
 *   18 People Road, Huangpu，收货地址为 16 Century Avenue, Building 3, Shanghai，且尚无评价。
 * - V6 坐标：门店 1 为 31.2335/121.4752；订单 1003 收货快照为 31.2350/121.5055。
 * - V4 种子：订单 1011 属于顾客 5，状态为 DELIVERING，已分配骑手 3 并在门店 1 取餐。
 * - 评价写入使用 rating=5、comment="Runtime location test" 与两张受控 review 图片路径。
 * - 使用 Spring Boot 完整上下文和真实 MySQL 8.4；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - 顾客 1 读取订单 1003 时获得取餐与收货地址，以及后端持久化坐标。
 * - 订单 1003 的 assignedAt、pickedUpAt、deliveredAt 均非空且 canReview=true。
 * - 写入评价后，追踪响应变为 reviewSubmitted=true、canReview=false。
 * - 配送中的订单 1011 返回 assignedAt、pickedUpAt，deliveredAt 为空且不可评价。
 * - 共运行 2 个测试，期望 2 个通过；测试事务结束时回滚，不污染种子数据库。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 在全新 MySQL 8.4 库执行 V1-V6 迁移。
 * 2. 调用 OrderTrackingService 读取带位置信息的追踪快照并断言时间戳与评价资格。
 * 3. 调用 ReviewService 写入评价与图片，再读取追踪快照确认评价状态更新。
 */
package com.quickbite.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.delivery.internal.OrderTrackingService;
import com.quickbite.modules.delivery.internal.TrackingSnapshotView;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.review.internal.ReviewCreateRequest;
import com.quickbite.modules.review.internal.ReviewService;
import com.quickbite.modules.review.internal.ReviewView;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 验证顾客追踪位置快照、评价资格与评价事务在真实 MySQL 上的完整读写。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")
class CustomerFulfillmentIntegrationTest {

    @Autowired
    private OrderTrackingService orderTrackingService;

    @Autowired
    private ReviewService reviewService;

    /** 已送达订单必须返回取送位置，并在评价后关闭 canReview。 */
    @Test
    void tracksDeliveredOrderLocationAndUpdatesReviewEligibility() {
        TrackingSnapshotView before = orderTrackingService.getTracking(1L, 1003L);

        assertEquals(OrderStatus.DELIVERED, before.status());
        assertEquals("QuickBite Central Kitchen", before.storeName());
        assertEquals("Shanghai", before.storeCity());
        assertEquals("18 People Road, Huangpu", before.storeAddress());
        assertEquals(new BigDecimal("31.2335000"), before.storeLatitude());
        assertEquals(new BigDecimal("121.4752000"), before.storeLongitude());
        assertEquals("16 Century Avenue, Building 3, Shanghai", before.deliveryAddress());
        assertEquals(new BigDecimal("31.2350000"), before.deliveryLatitude());
        assertEquals(new BigDecimal("121.5055000"), before.deliveryLongitude());
        assertNotNull(before.assignedAt());
        assertNotNull(before.pickedUpAt());
        assertNotNull(before.deliveredAt());
        assertTrue(before.canReview());
        assertFalse(before.reviewSubmitted());

        List<String> images = List.of(
                "quickbite-media/reviews/2026/12/runtime-customer-1.jpg",
                "quickbite-media/reviews/2026/12/runtime-customer-2.jpg");
        ReviewView review =
                reviewService.createReview(1L, 1003L, new ReviewCreateRequest(5, "Runtime location test", images));
        assertEquals(5, review.rating());
        assertEquals(images, review.imageUrls());

        TrackingSnapshotView after = orderTrackingService.getTracking(1L, 1003L);
        assertFalse(after.canReview());
        assertTrue(after.reviewSubmitted());
    }

    /** 配送中的订单必须返回已取餐时间与取送位置，但不可评价。 */
    @Test
    void tracksActiveDeliveryLocationAndTimestamps() {
        TrackingSnapshotView tracking = orderTrackingService.getTracking(5L, 1011L);

        assertEquals(OrderStatus.DELIVERING, tracking.status());
        assertEquals("QuickBite Central Kitchen", tracking.storeName());
        assertEquals("Shanghai", tracking.storeCity());
        assertEquals("18 People Road, Huangpu", tracking.storeAddress());
        assertEquals(new BigDecimal("31.2335000"), tracking.storeLatitude());
        assertEquals(new BigDecimal("121.4752000"), tracking.storeLongitude());
        assertEquals("321 Huaihai Middle Road, Shanghai", tracking.deliveryAddress());
        assertEquals(new BigDecimal("31.2155000"), tracking.deliveryLatitude());
        assertEquals(new BigDecimal("121.4613000"), tracking.deliveryLongitude());
        assertNotNull(tracking.assignedAt());
        assertNotNull(tracking.pickedUpAt());
        assertNull(tracking.deliveredAt());
        assertFalse(tracking.canReview());
        assertFalse(tracking.reviewSubmitted());
    }
}
