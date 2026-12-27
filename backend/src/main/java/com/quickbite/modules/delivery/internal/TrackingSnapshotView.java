package com.quickbite.modules.delivery.internal;

import com.quickbite.modules.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * 顾客观看订单履约进度与地图位置所需的快照。
 *
 * @param orderId 订单 ID
 * @param storeId 门店 ID
 * @param status 订单当前状态
 * @param storeName 取餐门店名称
 * @param storeCity 取餐门店所在城市
 * @param storeAddress 取餐门店街道地址
 * @param storeLatitude 取餐门店 WGS84 纬度
 * @param storeLongitude 取餐门店 WGS84 经度
 * @param deliveryAddress 顾客收货地址
 * @param deliveryLatitude 订单快照中的收货 WGS84 纬度
 * @param deliveryLongitude 订单快照中的收货 WGS84 经度
 * @param assignedAt 骑手抢单时间；未分配时为 {@code null}
 * @param pickedUpAt 取餐时间；未取餐时为 {@code null}
 * @param deliveredAt 送达时间；未送达时为 {@code null}
 * @param canReview 订单已送达且尚未评价时为 {@code true}
 * @param reviewSubmitted 是否已经提交评价
 */
public record TrackingSnapshotView(
        long orderId,
        long storeId,
        OrderStatus status,
        String storeName,
        String storeCity,
        String storeAddress,
        BigDecimal storeLatitude,
        BigDecimal storeLongitude,
        String deliveryAddress,
        BigDecimal deliveryLatitude,
        BigDecimal deliveryLongitude,
        Instant assignedAt,
        Instant pickedUpAt,
        Instant deliveredAt,
        boolean canReview,
        boolean reviewSubmitted) {}
