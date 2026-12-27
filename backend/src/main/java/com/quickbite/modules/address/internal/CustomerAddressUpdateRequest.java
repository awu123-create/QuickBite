package com.quickbite.modules.address.internal;

import java.math.BigDecimal;

/**
 * 更新顾客收货地址的部分请求。
 *
 * @param label 新地址标签；省略时保持原值
 * @param recipientName 新收货人姓名；省略时保持原值
 * @param recipientPhone 新收货人电话；省略时保持原值
 * @param city 新收货城市；省略时保持原值
 * @param addressLine 新街道与门牌地址；省略时保持原值
 * @param latitude 新 WGS84 纬度；省略时保持原值
 * @param longitude 新 WGS84 经度；省略时保持原值
 * @param isDefault 是否切换默认状态；省略时保持原值
 */
public record CustomerAddressUpdateRequest(
        String label,
        String recipientName,
        String recipientPhone,
        String city,
        String addressLine,
        BigDecimal latitude,
        BigDecimal longitude,
        Boolean isDefault) {}
