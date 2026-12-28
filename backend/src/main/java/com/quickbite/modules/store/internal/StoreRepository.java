package com.quickbite.modules.store.internal;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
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
     * 查询指定商家账号拥有的全部门店。
     *
     * @param merchantId 商家用户 ID
     * @return 按授权创建顺序排列的门店列表
     */
    public List<MerchantStoreView> listByMerchant(long merchantId) {
        return jdbcClient
                .sql(
                        """
                        SELECT s.store_id,
                               s.name,
                               s.cuisine_type,
                               s.description,
                               s.logo_url,
                               s.city,
                               s.address,
                               s.phone,
                               s.opening_hours,
                               s.is_open
                          FROM store s
                          JOIN merchant_store ms ON ms.store_id = s.store_id
                         WHERE ms.user_id = :merchantId
                         ORDER BY ms.created_at ASC, s.store_id ASC
                        """)
                .param("merchantId", merchantId)
                .query((resultSet, rowNumber) -> mapStore(resultSet))
                .list();
    }

    /**
     * 查询指定商家账号拥有的单家门店。
     *
     * @param merchantId 商家用户 ID
     * @param storeId 门店 ID
     * @return 门店存在且属于该商家时返回资料
     */
    public Optional<MerchantStoreView> findByMerchant(long merchantId, long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT s.store_id,
                               s.name,
                               s.cuisine_type,
                               s.description,
                               s.logo_url,
                               s.city,
                               s.address,
                               s.phone,
                               s.opening_hours,
                               s.is_open
                          FROM store s
                          JOIN merchant_store ms ON ms.store_id = s.store_id
                         WHERE ms.user_id = :merchantId
                           AND s.store_id = :storeId
                        """)
                .param("merchantId", merchantId)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> mapStore(resultSet))
                .optional();
    }

    /**
     * 创建门店并立即授予指定商家用户管理权限。
     *
     * @param userId 商家用户 ID
     * @param name 门店名称
     * @param city 门店所在城市
     * @param address 门店街道地址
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
            String phone,
            String openingHours,
            String cuisineType,
            String description) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO store (
                            name, cuisine_type, description, city, address, phone,
                            opening_hours, is_open, created_at, updated_at
                        )
                        VALUES (
                            :name, :cuisineType, :description, :city, :address, :phone,
                            :openingHours, 1, NOW(), NOW()
                        )
                        """)
                .param("name", name)
                .param("cuisineType", cuisineType)
                .param("description", description)
                .param("city", city)
                .param("address", address)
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

    private static MerchantStoreView mapStore(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new MerchantStoreView(
                resultSet.getLong("store_id"),
                resultSet.getString("name"),
                resultSet.getString("cuisine_type"),
                resultSet.getString("description"),
                resultSet.getString("logo_url"),
                resultSet.getString("city"),
                resultSet.getString("address"),
                resultSet.getString("phone"),
                resultSet.getString("opening_hours"),
                resultSet.getBoolean("is_open"));
    }
}
