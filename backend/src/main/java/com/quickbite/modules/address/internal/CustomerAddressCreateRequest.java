package com.quickbite.modules.address.internal;

import java.math.BigDecimal;

/**
 * 新增顾客收货地址请求。
 *
 * @param label 地址标签
 * @param recipientName 收货人姓名
 * @param recipientPhone 收货人电话
 * @param city 收货城市
 * @param addressLine 街道与门牌地址
 * @param latitude WGS84 纬度，范围 -90 至 90
 * @param longitude WGS84 经度，范围 -180 至 180
 * @param isDefault 是否设为默认地址；省略时首个地址自动默认
 */
public record CustomerAddressCreateRequest(
        String label,
        String recipientName,
        String recipientPhone,
        String city,
        String addressLine,
        BigDecimal latitude,
        BigDecimal longitude,
        Boolean isDefault) {}
