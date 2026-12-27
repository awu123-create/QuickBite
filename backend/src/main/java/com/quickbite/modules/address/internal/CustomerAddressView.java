package com.quickbite.modules.address.internal;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 当前顾客地址簿中的收货地址。
 *
 * @param addressId 地址 ID
 * @param label 地址标签
 * @param recipientName 收货人姓名快照来源
 * @param recipientPhone 收货人电话快照来源
 * @param city 收货城市
 * @param addressLine 街道与门牌地址
 * @param latitude WGS84 纬度
 * @param longitude WGS84 经度
 * @param isDefault 是否为默认地址
 * @param createdAt 创建时间
 * @param updatedAt 最近更新时间
 */
public record CustomerAddressView(
        long addressId,
        String label,
        String recipientName,
        String recipientPhone,
        String city,
        String addressLine,
        BigDecimal latitude,
        BigDecimal longitude,
        boolean isDefault,
        Instant createdAt,
        Instant updatedAt) {}
