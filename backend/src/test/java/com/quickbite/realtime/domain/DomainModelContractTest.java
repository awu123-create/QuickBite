/*
 * 测试数据：
 * - 固定时间：createdAt 与 occurredAt 为 2026-12-17T13:40:00Z，updatedAt 为 2026-12-17T13:45:00Z。
 * - Courier：userId=1，vehicleType=EBIKE，isAvailable=true。
 * - Delivery：orderId=11，courierId、assignedAt、pickedUpAt、deliveredAt 均为 null。
 * - Review：orderId=11，rating=5，comment=null；ReviewImage：imageId=21，orderId=11，
 *   imageUrl="reviews/2026/12/21.png"，sortOrder=0。
 * - OrderStatusChangedEvent：orderId=11，storeId=18，status="PREPARING"。
 * - DeliveryPoolChangedEvent：orderId=11，storeId=18，action="CLAIMED"。
 *
 * 期望结果：
 * - 订单状态、车型和配送池动作枚举的常量集合与顺序和已冻结契约完全一致。
 * - 各 record 的访问器返回输入值，允许为空的字段保持 null。
 * - 两个事件 record 完整保留订单、门店、状态/动作名称和发生时间。
 * - 共运行 3 个测试，期望 3 个通过、0 个失败、0 个错误。
 *
 * 测试过程：
 * 1. 通过 Enum.values() 提取枚举名称并断言其与冻结契约一致。
 * 2. 构造 Courier、Delivery、Review、ReviewImage 测试样例并逐一断言字段值。
 * 3. 构造状态事件和配送池事件并断言其字段形状。
 * 本测试是纯 Java 契约测试，不启动 Spring 上下文，也不连接数据库。
 */
package com.quickbite.realtime.domain;

import com.quickbite.realtime.event.DeliveryPoolChangedEvent;
import com.quickbite.realtime.event.OrderStatusChangedEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证领域枚举、数据记录与事件契约是否保持已冻结的字段和取值。
 */
class DomainModelContractTest {

    /** 验证三个枚举的常量集合及顺序与已冻结契约完全一致。 */
    @Test
    void domainEnumsMatchFrozenContract() {
        assertEquals(
                List.of(
                        "PENDING_PAYMENT",
                        "PAID",
                        "PREPARING",
                        "READY",
                        "DELIVERING",
                        "DELIVERED",
                        "CANCELLED"
                ),
                names(OrderStatus.values())
        );
        assertEquals(
                List.of("BICYCLE", "EBIKE", "MOTORCYCLE"),
                names(VehicleType.values())
        );
        assertEquals(
                List.of("CREATED", "CLAIMED"),
                names(DeliveryPoolAction.values())
        );
    }

    /** 验证四个领域 record 的字段访问器与可空语义。 */
    @Test
    void recordsExposePdmFieldsAndNullableColumns() {
        Instant createdAt = Instant.parse("2026-12-17T13:40:00Z");
        Instant updatedAt = Instant.parse("2026-12-17T13:45:00Z");

        Courier courier = new Courier(1L, VehicleType.EBIKE, true, createdAt, updatedAt);
        assertEquals(1L, courier.userId());
        assertEquals(VehicleType.EBIKE, courier.vehicleType());
        assertTrue(courier.isAvailable());
        assertEquals(createdAt, courier.createdAt());
        assertEquals(updatedAt, courier.updatedAt());

        Delivery delivery = new Delivery(11L, null, null, null, null, createdAt, updatedAt);
        assertEquals(11L, delivery.orderId());
        assertNull(delivery.courierId());
        assertNull(delivery.assignedAt());
        assertNull(delivery.pickedUpAt());
        assertNull(delivery.deliveredAt());
        assertEquals(createdAt, delivery.createdAt());
        assertEquals(updatedAt, delivery.updatedAt());

        Review review = new Review(11L, 5, null, createdAt);
        assertEquals(11L, review.orderId());
        assertEquals(5, review.rating());
        assertNull(review.comment());
        assertEquals(createdAt, review.createdAt());

        ReviewImage image = new ReviewImage(21L, 11L, "reviews/2026/12/21.png", 0, createdAt);
        assertEquals(21L, image.imageId());
        assertEquals(11L, image.orderId());
        assertEquals("reviews/2026/12/21.png", image.imageUrl());
        assertEquals(0, image.sortOrder());
        assertEquals(createdAt, image.createdAt());
    }

    /** 验证两个领域事件 record 的字段形状及事件数据。 */
    @Test
    void eventRecordsKeepFrozenShape() {
        Instant occurredAt = Instant.parse("2026-12-17T13:40:00Z");

        OrderStatusChangedEvent orderEvent = new OrderStatusChangedEvent(
                11L,
                18L,
                "PREPARING",
                occurredAt
        );
        assertEquals(11L, orderEvent.orderId());
        assertEquals(18L, orderEvent.storeId());
        assertEquals("PREPARING", orderEvent.status());
        assertEquals(occurredAt, orderEvent.occurredAt());

        DeliveryPoolChangedEvent poolEvent = new DeliveryPoolChangedEvent(
                11L,
                18L,
                "CLAIMED",
                occurredAt
        );
        assertEquals(11L, poolEvent.orderId());
        assertEquals(18L, poolEvent.storeId());
        assertEquals("CLAIMED", poolEvent.action());
        assertEquals(occurredAt, poolEvent.occurredAt());
    }

    private static List<String> names(Enum<?>[] values) {
        List<String> names = new ArrayList<>(values.length);
        for (Enum<?> value : values) {
            names.add(value.name());
        }
        return List.copyOf(names);
    }
}
