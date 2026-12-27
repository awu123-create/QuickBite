package com.quickbite.modules.address.internal;

import com.quickbite.platform.persistence.JdbcTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 顾客收货地址表持久化仓储。
 */
@Repository
public class CustomerAddressRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public CustomerAddressRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询顾客全部地址，默认地址优先并按最近更新时间倒序。
     *
     * @param userId 当前顾客用户 ID
     * @return 地址列表
     */
    public List<CustomerAddressView> listByUser(long userId) {
        return jdbcClient
                .sql(
                        """
                        SELECT address_id,
                               label,
                               recipient_name,
                               recipient_phone,
                               city,
                               address_line,
                               latitude,
                               longitude,
                               is_default,
                               created_at,
                               updated_at
                          FROM customer_address
                         WHERE user_id = :userId
                         ORDER BY is_default DESC, updated_at DESC, address_id DESC
                        """)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> new CustomerAddressView(
                        resultSet.getLong("address_id"),
                        resultSet.getString("label"),
                        resultSet.getString("recipient_name"),
                        resultSet.getString("recipient_phone"),
                        resultSet.getString("city"),
                        resultSet.getString("address_line"),
                        resultSet.getBigDecimal("latitude"),
                        resultSet.getBigDecimal("longitude"),
                        resultSet.getBoolean("is_default"),
                        JdbcTime.instant(resultSet, "created_at"),
                        JdbcTime.instant(resultSet, "updated_at")))
                .list();
    }

    /**
     * 查询当前顾客拥有的单条地址。
     *
     * @param userId 当前顾客用户 ID
     * @param addressId 地址 ID
     * @return 地址存在且归属当前顾客时返回地址
     */
    public Optional<CustomerAddressView> findOwned(long userId, long addressId) {
        return jdbcClient
                .sql(
                        """
                        SELECT address_id,
                               label,
                               recipient_name,
                               recipient_phone,
                               city,
                               address_line,
                               latitude,
                               longitude,
                               is_default,
                               created_at,
                               updated_at
                          FROM customer_address
                         WHERE user_id = :userId
                           AND address_id = :addressId
                        """)
                .param("userId", userId)
                .param("addressId", addressId)
                .query((resultSet, rowNumber) -> new CustomerAddressView(
                        resultSet.getLong("address_id"),
                        resultSet.getString("label"),
                        resultSet.getString("recipient_name"),
                        resultSet.getString("recipient_phone"),
                        resultSet.getString("city"),
                        resultSet.getString("address_line"),
                        resultSet.getBigDecimal("latitude"),
                        resultSet.getBigDecimal("longitude"),
                        resultSet.getBoolean("is_default"),
                        JdbcTime.instant(resultSet, "created_at"),
                        JdbcTime.instant(resultSet, "updated_at")))
                .optional();
    }

    /**
     * 判断当前顾客是否已有任何地址。
     *
     * @param userId 当前顾客用户 ID
     * @return 至少一条地址时为 {@code true}
     */
    public boolean hasAny(long userId) {
        return jdbcClient
                .sql("SELECT EXISTS (SELECT 1 FROM customer_address WHERE user_id = :userId)")
                .param("userId", userId)
                .query(Boolean.class)
                .single();
    }

    /**
     * 取消当前顾客原默认标记。
     *
     * @param userId 当前顾客用户 ID
     */
    public void clearDefaults(long userId) {
        jdbcClient
                .sql(
                        """
                        UPDATE customer_address
                           SET is_default = 0,
                               updated_at = updated_at
                         WHERE user_id = :userId
                           AND is_default = 1
                        """)
                .param("userId", userId)
                .update();
    }

    /**
     * 新增收货地址。
     *
     * @param userId 当前顾客用户 ID
     * @param label 地址标签
     * @param recipientName 收货人姓名
     * @param recipientPhone 收货人电话
     * @param city 城市
     * @param addressLine 街道地址
     * @param latitude WGS84 纬度
     * @param longitude WGS84 经度
     * @param isDefault 是否默认
     * @return 数据库生成的地址 ID
     */
    public long insert(
            long userId,
            String label,
            String recipientName,
            String recipientPhone,
            String city,
            String addressLine,
            BigDecimal latitude,
            BigDecimal longitude,
            boolean isDefault) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO customer_address (
                            user_id, label, recipient_name, recipient_phone, city,
                            address_line, latitude, longitude, is_default, created_at, updated_at
                        )
                        VALUES (
                            :userId, :label, :recipientName, :recipientPhone, :city,
                            :addressLine, :latitude, :longitude, :isDefault, NOW(), NOW()
                        )
                        """)
                .param("userId", userId)
                .param("label", label)
                .param("recipientName", recipientName)
                .param("recipientPhone", recipientPhone)
                .param("city", city)
                .param("addressLine", addressLine)
                .param("latitude", latitude)
                .param("longitude", longitude)
                .param("isDefault", isDefault ? 1 : 0)
                .update(keyHolder, "address_id");
        if (inserted != 1) {
            throw new IllegalStateException("Address row was not inserted.");
        }
        return Objects.requireNonNull(keyHolder.getKey(), "address_id was not generated")
                .longValue();
    }

    /**
     * 更新当前顾客已拥有的完整地址值。
     *
     * @param userId 当前顾客用户 ID
     * @param addressId 地址 ID
     * @param label 地址标签
     * @param recipientName 收货人姓名
     * @param recipientPhone 收货人电话
     * @param city 城市
     * @param addressLine 街道地址
     * @param latitude WGS84 纬度
     * @param longitude WGS84 经度
     * @param isDefault 是否默认
     * @return 受影响行数，正常为 1
     */
    public int update(
            long userId,
            long addressId,
            String label,
            String recipientName,
            String recipientPhone,
            String city,
            String addressLine,
            BigDecimal latitude,
            BigDecimal longitude,
            boolean isDefault) {
        return jdbcClient
                .sql(
                        """
                        UPDATE customer_address
                           SET label = :label,
                               recipient_name = :recipientName,
                               recipient_phone = :recipientPhone,
                               city = :city,
                               address_line = :addressLine,
                               latitude = :latitude,
                               longitude = :longitude,
                               is_default = :isDefault,
                               updated_at = NOW()
                         WHERE user_id = :userId
                           AND address_id = :addressId
                        """)
                .param("userId", userId)
                .param("addressId", addressId)
                .param("label", label)
                .param("recipientName", recipientName)
                .param("recipientPhone", recipientPhone)
                .param("city", city)
                .param("addressLine", addressLine)
                .param("latitude", latitude)
                .param("longitude", longitude)
                .param("isDefault", isDefault ? 1 : 0)
                .update();
    }

    /**
     * 物理删除当前顾客拥有的地址。
     *
     * @param userId 当前顾客用户 ID
     * @param addressId 地址 ID
     * @return 受影响行数
     */
    public int deleteOwned(long userId, long addressId) {
        return jdbcClient
                .sql(
                        """
                        DELETE FROM customer_address
                         WHERE user_id = :userId
                           AND address_id = :addressId
                        """)
                .param("userId", userId)
                .param("addressId", addressId)
                .update();
    }

    /**
     * 查询当前顾客最近更新的剩余地址 ID，用于删除默认地址后的默认提升。
     *
     * @param userId 当前顾客用户 ID
     * @return 存在剩余地址时返回地址 ID
     */
    public Optional<Long> findLatestOwnedId(long userId) {
        return jdbcClient
                .sql(
                        """
                        SELECT address_id
                          FROM customer_address
                         WHERE user_id = :userId
                         ORDER BY updated_at DESC, address_id DESC
                         LIMIT 1
                        """)
                .param("userId", userId)
                .query(Long.class)
                .optional();
    }

    /**
     * 将指定地址标记为当前顾客默认地址。
     *
     * @param userId 当前顾客用户 ID
     * @param addressId 地址 ID
     */
    public void markDefault(long userId, long addressId) {
        jdbcClient
                .sql(
                        """
                        UPDATE customer_address
                           SET is_default = 1,
                               updated_at = updated_at
                         WHERE user_id = :userId
                           AND address_id = :addressId
                        """)
                .param("userId", userId)
                .param("addressId", addressId)
                .update();
    }
}
