package com.quickbite.modules.store.internal;

import java.math.BigDecimal;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 门店与商家门店授权表 {@code store}、{@code merchant_store} 的持久化仓储。
 */
@Repository
public class StoreRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public StoreRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 创建门店并立即授予指定商家用户管理权限。
     *
     * @param userId 商家用户 ID
     * @param name 门店名称
     * @param city 门店所在城市
     * @param address 门店街道地址
     * @param latitude WGS84 纬度
     * @param longitude WGS84 经度
     * @param phone 门店联系电话
     * @param openingHours 营业时间说明
     * @param cuisineType 菜系类型；未填写时为 {@code null}
     * @param description 门店简介；未填写时为 {@code null}
     * @return 新创建的 {@code store.store_id}
     */
    public long createWithMerchantOwner(
            long userId,
            String name,
            String city,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            String phone,
            String openingHours,
            String cuisineType,
            String description) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO store (
                            name, cuisine_type, description, city, address, latitude, longitude, phone,
                            opening_hours, is_open, created_at, updated_at
                        )
                        VALUES (
                            :name, :cuisineType, :description, :city, :address,
                            :latitude, :longitude, :phone,
                            :openingHours, 1, NOW(), NOW()
                        )
                        """)
                .param("name", name)
                .param("cuisineType", cuisineType)
                .param("description", description)
                .param("city", city)
                .param("address", address)
                .param("latitude", latitude)
                .param("longitude", longitude)
                .param("phone", phone)
                .param("openingHours", openingHours)
                .update(keyHolder, "store_id");
        if (inserted != 1) {
            throw new IllegalStateException("Store row was not inserted.");
        }
        Number generatedStoreId = Objects.requireNonNull(keyHolder.getKey(), "store_id was not generated.");
        long storeId = generatedStoreId.longValue();

        int linked = jdbcClient
                .sql(
                        """
                        INSERT INTO merchant_store (user_id, store_id, created_at)
                        VALUES (:userId, :storeId, NOW())
                        """)
                .param("userId", userId)
                .param("storeId", storeId)
                .update();
        if (linked != 1) {
            throw new IllegalStateException("Merchant store authorization was not inserted.");
        }
        return storeId;
    }
}
