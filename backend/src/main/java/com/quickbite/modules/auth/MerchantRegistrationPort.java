package com.quickbite.modules.auth;

import java.math.BigDecimal;

/**
 * 认证模块在商家自助注册事务中创建首店和商家授权的跨模块端口。
 *
 * <p>端口由门店模块实现，保证 {@code store} 与 {@code merchant_store} 的写 SQL
 * 仅位于门店模块，同时与 {@code app_user} 写入处于同一个本地事务。
 */
public interface MerchantRegistrationPort {

    /**
     * 创建商家首店并建立当前商家用户的管理授权。
     *
     * @param userId 新创建的 {@code app_user.user_id}
     * @param name 门店名称
     * @param city 门店所在城市
     * @param address 门店街道地址
     * @param latitude 门店 WGS84 纬度
     * @param longitude 门店 WGS84 经度
     * @param phone 门店联系电话
     * @param openingHours 营业时间说明
     * @param cuisineType 菜系类型；未填写时为 {@code null}
     * @param description 门店简介；未填写时为 {@code null}
     * @return 新创建的 {@code store.store_id}
     */
    long createMerchantStore(
            long userId,
            String name,
            String city,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            String phone,
            String openingHours,
            String cuisineType,
            String description);
}
