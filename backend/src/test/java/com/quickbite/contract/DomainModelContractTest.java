/*
 * 测试数据：
 * - 固定时间：createdAt 与 occurredAt 为 2026-12-17T13:40:00Z，updatedAt 为 2026-12-17T13:45:00Z。
 * - Courier：userId=1，vehicleType=EBIKE，isAvailable=true。
 * - Delivery：orderId=11，courierId、assignedAt、pickedUpAt、deliveredAt 均为 null。
 * - Review：orderId=11，rating=5，comment=null；ReviewImage：imageId=21，orderId=11，
 *   imageUrl="reviews/2026/12/21.png"，sortOrder=0。
 * - OrderStatusChangedEvent：orderId=11，storeId=18，status="PREPARING"。
 * - DeliveryPoolChangedEvent：orderId=11，storeId=18，action="CLAIMED"。
 * - ApiResponse.ok("healthy") 与 ApiResponse.error(40900, "conflict")。
 * - ConnectedSignal、OrderStatusSignal、DeliveryPoolSignal 固定 occurredAt/connectedAt 为上述时间。
 *
 * 期望结果：
 * - 订单状态、车型和配送池动作枚举的常量集合与顺序和已冻结契约完全一致。
 * - 各 record 的访问器返回输入值，允许为空的字段保持 null。
 * - 两个事件 record 完整保留订单、门店、状态/动作名称和发生时间。
 * - ApiResponse.ok 返回 code=0、message="ok" 与 data；ApiResponse.error 返回指定非零 code、message 与 null data。
 * - 三个 SSE 信号 record 的访问器原样返回构造字段。
 * - 共运行 5 个测试，期望 5 个通过、0 个失败、0 个错误。
 *
 * 测试过程：
 * 1. 通过 Enum.values() 提取枚举名称并断言其与冻结契约一致。
 * 2. 构造 Courier、Delivery、Review、ReviewImage 测试样例并逐一断言字段值。
 * 3. 构造状态事件和配送池事件并断言其字段形状。
 * 4. 构造统一响应信封与三个 SSE 信号并断言其字段形状。
 * 本测试是纯 Java 契约测试，不启动 Spring 上下文，也不连接数据库。
 */
package com.quickbite.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.courier.VehicleType;
import com.quickbite.modules.courier.internal.Courier;
import com.quickbite.modules.delivery.DeliveryPoolAction;
import com.quickbite.modules.delivery.DeliveryPoolChangedEvent;
import com.quickbite.modules.delivery.DeliveryPoolSignal;
import com.quickbite.modules.delivery.internal.Delivery;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.OrderStatusChangedEvent;
import com.quickbite.modules.order.OrderStatusSignal;
import com.quickbite.modules.review.internal.Review;
import com.quickbite.modules.review.internal.ReviewImage;
import com.quickbite.platform.api.ApiResponse;
import com.quickbite.platform.sse.ConnectedSignal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 验证领域枚举、数据记录与事件契约是否保持已冻结的字段和取值。
 */
class DomainModelContractTest {

    /** 验证三个枚举的常量集合及顺序与已冻结契约完全一致。 */
    @Test
    void domainEnumsMatchFrozenContract() {
        assertEquals(
                List.of("PENDING_PAYMENT", "PAID", "PREPARING", "READY", "DELIVERING", "DELIVERED", "CANCELLED"),
                names(OrderStatus.values()));
        assertEquals(List.of("BICYCLE", "EBIKE", "MOTORCYCLE"), names(VehicleType.values()));
        assertEquals(List.of("CREATED", "CLAIMED"), names(DeliveryPoolAction.values()));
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

        OrderStatusChangedEvent orderEvent = new OrderStatusChangedEvent(11L, 18L, "PREPARING", occurredAt);
        assertEquals(11L, orderEvent.orderId());
        assertEquals(18L, orderEvent.storeId());
        assertEquals("PREPARING", orderEvent.status());
        assertEquals(occurredAt, orderEvent.occurredAt());

        DeliveryPoolChangedEvent poolEvent = new DeliveryPoolChangedEvent(11L, 18L, "CLAIMED", occurredAt);
        assertEquals(11L, poolEvent.orderId());
        assertEquals(18L, poolEvent.storeId());
        assertEquals("CLAIMED", poolEvent.action());
        assertEquals(occurredAt, poolEvent.occurredAt());
    }

    /** 验证统一响应信封 ok 与 error 的字段契约。 */
    @Test
    void apiResponseEnvelopeKeepsContract() {
        ApiResponse<String> ok = ApiResponse.ok("healthy");
        assertEquals(0, ok.code());
        assertEquals("ok", ok.message());
        assertEquals("healthy", ok.data());

        ApiResponse<Void> error = ApiResponse.error(40900, "conflict");
        assertEquals(40900, error.code());
        assertEquals("conflict", error.message());
        assertNull(error.data());
    }

    /** 验证连接、订单状态与配送池三个 SSE 最小刷新信号的字段形状。 */
    @Test
    void sseSignalsKeepFrozenShape() {
        Instant now = Instant.parse("2026-12-17T13:40:00Z");

        ConnectedSignal connected = new ConnectedSignal(now);
        assertEquals(now, connected.connectedAt());

        OrderStatusSignal statusSignal = new OrderStatusSignal(11L, 18L, "READY", now);
        assertEquals(11L, statusSignal.orderId());
        assertEquals(18L, statusSignal.storeId());
        assertEquals("READY", statusSignal.status());
        assertEquals(now, statusSignal.occurredAt());

        DeliveryPoolSignal poolSignal = new DeliveryPoolSignal(11L, 18L, "CREATED", now);
        assertEquals(11L, poolSignal.orderId());
        assertEquals(18L, poolSignal.storeId());
        assertEquals("CREATED", poolSignal.action());
        assertEquals(now, poolSignal.occurredAt());
    }

    private static List<String> names(Enum<?>[] values) {
        List<String> names = new ArrayList<>(values.length);
        for (Enum<?> value : values) {
            names.add(value.name());
        }
        return List.copyOf(names);
    }
}
