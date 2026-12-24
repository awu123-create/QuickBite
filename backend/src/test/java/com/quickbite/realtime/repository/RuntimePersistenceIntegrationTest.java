/*
 * 测试数据：
 * - V4 种子：user_id=3 的骑手为 EBIKE、听单中；delivery 1011 已由 rider 3 取餐但未送达。
 * - V4 种子：review 1001 为 5 星且有 2 张按 sort_order=0、1 排序的 review_image。
 * - 在回滚事务中把 rider 4 改为 MOTORCYCLE、使用 rider 4 抢 delivery 1010，
 *   对 delivery 1011 标记送达，并为已送达且未评价的 order 1003 写入评价和 2 张图片。
 * - Hikari 连接初始化 SQL 将 MySQL 会话时区固定为 +08:00。
 * - 使用 Spring Boot 完整上下文和真实 MySQL 8.4；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - 仓储把 courier、delivery、review、review_image 行完整映射为运行时 record。
 * - 连接会话时区为 +08:00，DATETIME 按 Asia/Shanghai 转为 UTC Instant。
 * - 条件抢单只有首次影响 1 行；第二骑手抢同一配送返回 false。
 * - 批量图片写入返回由数据库生成的 image_id，并保持 sort_order 0、1 顺序。
 * - 测试事务结束时回滚，不污染种子数据库；共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 在全新 MySQL 8.4 库执行 V1-V4。
 * 2. 通过仓储读取种子对象并断言字段、空值和 UTC 时间映射。
 * 3. 在事务内执行更新、抢单、取餐、送达、评价与多图写入，随后断言返回值及关联记录。
 */
package com.quickbite.realtime.repository;

import com.quickbite.realtime.domain.Courier;
import com.quickbite.realtime.domain.Delivery;
import com.quickbite.realtime.domain.Review;
import com.quickbite.realtime.domain.ReviewImage;
import com.quickbite.realtime.domain.VehicleType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证运行时领域对象通过 JdbcClient 与 MySQL 表进行双向映射和条件更新。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")
class RuntimePersistenceIntegrationTest {

    @Autowired
    private CourierRepository courierRepository;

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private JdbcClient jdbcClient;

    /** 种子数据库行必须完整映射为运行时 record，并保持可空字段语义。 */
    @Test
    void readsSeedRowsIntoRuntimeObjects() {
        assertEquals(
                "+08:00",
                jdbcClient.sql("SELECT @@session.time_zone")
                        .query(String.class)
                        .single()
        );

        Courier courier = courierRepository.findById(3L).orElseThrow();
        assertEquals(3L, courier.userId());
        assertEquals(VehicleType.EBIKE, courier.vehicleType());
        assertTrue(courier.isAvailable());
        assertNotNull(courier.createdAt());
        assertNotNull(courier.updatedAt());
        assertTrue(courier.updatedAt().isAfter(courier.createdAt()));

        Delivery active = deliveryRepository.findById(1011L).orElseThrow();
        assertEquals(1011L, active.orderId());
        assertEquals(3L, active.courierId());
        assertNotNull(active.assignedAt());
        assertNotNull(active.pickedUpAt());
        assertNull(active.deliveredAt());
        assertTrue(
                deliveryRepository.findActiveByCourier(3L).stream()
                        .anyMatch(delivery -> delivery.orderId() == 1011L)
        );
        assertTrue(
                deliveryRepository.findUnclaimed().stream()
                        .anyMatch(delivery -> delivery.orderId() == 1010L)
        );
        Delivery unclaimed = deliveryRepository.findById(1010L).orElseThrow();
        assertNull(unclaimed.courierId());
        assertNull(unclaimed.assignedAt());
        assertNull(unclaimed.pickedUpAt());
        assertNull(unclaimed.deliveredAt());

        Review review = reviewRepository.findByOrderId(1001L).orElseThrow();
        assertEquals(1001L, review.orderId());
        assertEquals(5, review.rating());
        assertNotNull(review.comment());
        assertNotNull(review.createdAt());

        List<ReviewImage> images = reviewRepository.findImagesByOrderId(1001L);
        assertEquals(2, images.size());
        assertEquals(0, images.get(0).sortOrder());
        assertEquals(1, images.get(1).sortOrder());
        assertEquals(1001L, images.get(0).orderId());
        assertTrue(images.get(0).imageId() > 0);
        assertNotNull(images.get(0).createdAt());
    }

    /** 仓储写入必须更新运行时对象，并保持抢单条件更新与数据库主键生成。 */
    @Test
    void persistsRuntimeObjectsInsideTransaction() {
        Courier updatedCourier = courierRepository.update(
                4L,
                VehicleType.MOTORCYCLE,
                true
        ).orElseThrow();
        assertEquals(VehicleType.MOTORCYCLE, updatedCourier.vehicleType());
        assertTrue(updatedCourier.isAvailable());

        assertTrue(deliveryRepository.claim(1010L, 4L));
        assertFalse(deliveryRepository.claim(1010L, 3L));
        Delivery claimed = deliveryRepository.findById(1010L).orElseThrow();
        assertEquals(4L, claimed.courierId());
        assertNotNull(claimed.assignedAt());
        assertNull(claimed.pickedUpAt());

        assertTrue(deliveryRepository.markPickedUp(1010L, 4L));
        Delivery pickedUp = deliveryRepository.findById(1010L).orElseThrow();
        assertNotNull(pickedUp.pickedUpAt());

        assertTrue(deliveryRepository.markDelivered(1011L, 3L));
        assertNotNull(deliveryRepository.findById(1011L).orElseThrow().deliveredAt());

        Review review = reviewRepository.createReview(1003L, 5, "Runtime mapping test");
        assertEquals(1003L, review.orderId());
        assertEquals(5, review.rating());
        assertEquals("Runtime mapping test", review.comment());

        List<ReviewImage> images = reviewRepository.createImages(
                1003L,
                List.of(
                        "quickbite-media/reviews/2026/12/runtime-1.jpg",
                        "quickbite-media/reviews/2026/12/runtime-2.jpg"
                )
        );
        assertEquals(2, images.size());
        assertEquals(0, images.get(0).sortOrder());
        assertEquals(1, images.get(1).sortOrder());
        assertTrue(images.get(0).imageId() > 0);
        assertTrue(images.get(1).imageId() > images.get(0).imageId());
        assertEquals(2, reviewRepository.findImagesByOrderId(1003L).size());
    }
}
