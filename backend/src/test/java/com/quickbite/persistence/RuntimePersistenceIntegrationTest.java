/*
 * 测试数据：
 * - V4 种子：user_id=3 的骑手为 EBIKE、听单中；delivery 1011 已由 rider 3 取餐但未送达。
 * - V4 种子：订单 1010 为 READY 且配送单未被领取；订单 1011 为 DELIVERING。
 * - V4 种子：review 1001 为 5 星且有 2 张按 sort_order=0、1 排序的 review_image。
 * - 在回滚事务中把 rider 4 改为 MOTORCYCLE，通过 CourierService 抢单 1010 并完成取餐、送达，
 *   再为已送达且未评价的 order 1003 写入评价和 2 张图片。
 * - 门店 2 的订单 1012 为 PAID，总额 36.00，明细仅含 itemId=6 的 "Spicy Beef Noodles"（单价 36.00、数量 1）。
 * - 在同一回滚事务中对订单 1012 依次执行商家接单与标记出餐。
 * - Hikari 连接初始化 SQL 将 MySQL 会话时区固定为 +08:00。
 * - 使用 Spring Boot 完整上下文和真实 MySQL 8.4；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - 仓储把 courier、delivery、review、review_image 行完整映射为运行时 record。
 * - 连接会话时区为 +08:00，DATETIME 按 Asia/Shanghai 转为 UTC Instant。
 * - 条件抢单只有首次影响 1 行；第二骑手抢同一配送返回 false。
 * - 骑手资料返回在途单数量，待抢池包含 1010，骑手订单列表包含 1011。
 * - CourierService 依次把订单 1010 从 READY 推进到 DELIVERING、DELIVERED，并写入对应时间戳。
 * - 批量图片写入返回由数据库生成的 image_id，并保持 sort_order 0、1 顺序。
 * - 商家订单快照正确映射门店 2 订单 1012 的金额与菜品明细；接单后推进为 PREPARING，出餐后推进为 READY 并生成未领取配送单。
 * - 测试事务结束时回滚，不污染种子数据库；共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 在全新 MySQL 8.4 库执行 V1-V4。
 * 2. 通过仓储读取种子对象并断言字段、空值和 UTC 时间映射。
 * 3. 通过 CourierService 读取骑手快照并执行资料更新、抢单、取餐和送达。
 * 4. 在事务内执行评价、多图写入以及订单 1012 接单与出餐，随后断言返回值及关联记录。
 */
package com.quickbite.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.courier.VehicleType;
import com.quickbite.modules.courier.internal.Courier;
import com.quickbite.modules.courier.internal.CourierProfileView;
import com.quickbite.modules.courier.internal.CourierRepository;
import com.quickbite.modules.courier.internal.CourierService;
import com.quickbite.modules.courier.internal.CourierUpdateRequest;
import com.quickbite.modules.delivery.DeliveryState;
import com.quickbite.modules.delivery.internal.Delivery;
import com.quickbite.modules.delivery.internal.DeliveryRepository;
import com.quickbite.modules.delivery.internal.MerchantOrderService;
import com.quickbite.modules.delivery.internal.MerchantOrderView;
import com.quickbite.modules.delivery.internal.OrderItemView;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.review.internal.Review;
import com.quickbite.modules.review.internal.ReviewImage;
import com.quickbite.modules.review.internal.ReviewRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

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
    private CourierService courierService;

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private MerchantOrderService merchantOrderService;

    @Autowired
    private JdbcClient jdbcClient;

    /** 种子数据库行必须完整映射为运行时 record，并保持可空字段语义。 */
    @Test
    void readsSeedRowsIntoRuntimeObjects() {
        assertEquals(
                "+08:00",
                jdbcClient.sql("SELECT @@session.time_zone").query(String.class).single());

        Courier courier = courierRepository.findById(3L).orElseThrow();
        assertEquals(3L, courier.userId());
        assertEquals(VehicleType.EBIKE, courier.vehicleType());
        assertTrue(courier.isAvailable());
        assertNotNull(courier.createdAt());
        assertNotNull(courier.updatedAt());
        assertTrue(courier.updatedAt().isAfter(courier.createdAt()));
        CourierProfileView profile = courierService.getProfile(3L);
        assertEquals(3L, profile.userId());
        assertEquals(VehicleType.EBIKE, profile.vehicleType());
        assertEquals(1L, profile.activeOrderCount());
        assertTrue(courierService.getDeliveryPool(3L).stream().anyMatch(item -> item.orderId() == 1010L));
        assertTrue(courierService.listOrders(3L).stream().anyMatch(order -> order.orderId() == 1011L));

        Delivery active = deliveryRepository.findById(1011L).orElseThrow();
        assertEquals(1011L, active.orderId());
        assertEquals(3L, active.courierId());
        assertNotNull(active.assignedAt());
        assertNotNull(active.pickedUpAt());
        assertNull(active.deliveredAt());
        assertTrue(
                deliveryRepository.findActiveByCourier(3L).stream().anyMatch(delivery -> delivery.orderId() == 1011L));
        assertTrue(deliveryRepository.findUnclaimed().stream().anyMatch(delivery -> delivery.orderId() == 1010L));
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

        MerchantOrderView paidOrder = merchantOrderService.getOrder(2L, 1012L);
        assertEquals(1012L, paidOrder.orderId());
        assertEquals(2L, paidOrder.storeId());
        assertEquals(OrderStatus.PAID, paidOrder.status());
        assertEquals(0, new BigDecimal("36.00").compareTo(paidOrder.totalAmount()));
        assertNull(paidOrder.delivery());
        assertEquals(1, paidOrder.items().size());
        OrderItemView item = paidOrder.items().getFirst();
        assertEquals(6L, item.itemId());
        assertEquals("Spicy Beef Noodles", item.itemName());
        assertEquals(0, new BigDecimal("36.00").compareTo(item.unitPrice()));
        assertEquals(1, item.quantity());
        assertTrue(merchantOrderService.listOrders(2L, "PAID").stream().anyMatch(order -> order.orderId() == 1012L));
    }

    /** 仓储写入必须更新运行时对象，并保持抢单条件更新与数据库主键生成。 */
    @Test
    void persistsRuntimeObjectsInsideTransaction() {
        CourierProfileView updatedProfile =
                courierService.updateProfile(4L, new CourierUpdateRequest("MOTORCYCLE", true));
        assertEquals(VehicleType.MOTORCYCLE, updatedProfile.vehicleType());
        assertTrue(updatedProfile.isAvailable());

        DeliveryState claimed = courierService.claimDelivery(4L, 1010L);
        assertEquals(4L, claimed.courierId());
        assertNotNull(claimed.assignedAt());
        assertNull(claimed.pickedUpAt());
        assertFalse(deliveryRepository.claim(1010L, 3L));

        DeliveryState pickedUp = courierService.pickupDelivery(4L, 1010L);
        assertEquals(OrderStatus.DELIVERING, pickedUp.status());
        assertNotNull(pickedUp.pickedUpAt());
        assertNull(pickedUp.deliveredAt());

        DeliveryState delivered = courierService.deliverDelivery(4L, 1010L);
        assertEquals(OrderStatus.DELIVERED, delivered.status());
        assertNotNull(delivered.deliveredAt());

        Review review = reviewRepository.createReview(1003L, 5, "Runtime mapping test");
        assertEquals(1003L, review.orderId());
        assertEquals(5, review.rating());
        assertEquals("Runtime mapping test", review.comment());

        List<ReviewImage> images = reviewRepository.createImages(
                1003L,
                List.of(
                        "quickbite-media/reviews/2026/12/runtime-1.jpg",
                        "quickbite-media/reviews/2026/12/runtime-2.jpg"));
        assertEquals(2, images.size());
        assertEquals(0, images.get(0).sortOrder());
        assertEquals(1, images.get(1).sortOrder());
        assertTrue(images.get(0).imageId() > 0);
        assertTrue(images.get(1).imageId() > images.get(0).imageId());
        assertEquals(2, reviewRepository.findImagesByOrderId(1003L).size());

        MerchantOrderView accepted = merchantOrderService.acceptOrder(2L, 1012L);
        assertEquals(OrderStatus.PREPARING, accepted.status());
        assertNull(deliveryRepository.findById(1012L).orElse(null));

        MerchantOrderView ready = merchantOrderService.readyOrder(2L, 1012L);
        assertEquals(OrderStatus.READY, ready.status());
        assertNotNull(ready.delivery());
        assertEquals(1012L, ready.delivery().orderId());
        Delivery createdDelivery = deliveryRepository.findById(1012L).orElseThrow();
        assertEquals(1012L, createdDelivery.orderId());
        assertNull(createdDelivery.courierId());
    }
}
