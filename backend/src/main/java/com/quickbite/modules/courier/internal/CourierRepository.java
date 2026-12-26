package com.quickbite.modules.courier.internal;

import com.quickbite.modules.courier.VehicleType;
import com.quickbite.platform.persistence.JdbcTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 骑手运行时对象 {@link Courier} 与 MySQL {@code courier} 表的持久化映射。
 */
@Repository
public class CourierRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public CourierRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * @param userId 骑手用户 ID
     * @return 对应骑手档案
     */
    public Optional<Courier> findById(long userId) {
        return jdbcClient
                .sql(
                        """
                        SELECT user_id, vehicle_type, is_available, created_at, updated_at
                          FROM courier
                         WHERE user_id = :userId
                        """)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> mapCourier(resultSet))
                .optional();
    }

    /**
     * 锁定当前骑手档案行，用于串行化听单状态切换与原子抢单。
     *
     * @param userId 骑手用户 ID
     * @return 被锁定的骑手档案；记录不存在时为空
     */
    public Optional<Courier> findByIdForUpdate(long userId) {
        return jdbcClient
                .sql(
                        """
                        SELECT user_id, vehicle_type, is_available, created_at, updated_at
                          FROM courier
                         WHERE user_id = :userId
                           FOR UPDATE
                        """)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> mapCourier(resultSet))
                .optional();
    }

    /**
     * 创建骑手档案并返回数据库生成的创建时间。
     *
     * @param userId 骑手用户 ID
     * @param vehicleType 初始车型
     * @param isAvailable 初始听单状态
     * @return 新建的骑手运行时对象
     */
    public Courier create(long userId, VehicleType vehicleType, boolean isAvailable) {
        Objects.requireNonNull(vehicleType, "vehicleType must not be null");
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO courier (
                            user_id, vehicle_type, is_available, created_at, updated_at
                        )
                        VALUES (:userId, :vehicleType, :isAvailable, NOW(), NOW())
                        """)
                .param("userId", userId)
                .param("vehicleType", vehicleType.name())
                .param("isAvailable", isAvailable)
                .update();
        if (inserted != 1) {
            throw new IllegalStateException("Courier row was not inserted.");
        }
        return findById(userId).orElseThrow(() -> new IllegalStateException("Inserted courier row was not found."));
    }

    /**
     * 更新骑手车型与听单状态并刷新 {@code updated_at}。
     *
     * @param userId 骑手用户 ID
     * @param vehicleType 新车型
     * @param isAvailable 新听单状态
     * @return 更新后的骑手对象；记录不存在时为空
     */
    public Optional<Courier> update(long userId, VehicleType vehicleType, boolean isAvailable) {
        Objects.requireNonNull(vehicleType, "vehicleType must not be null");
        int updated = jdbcClient
                .sql(
                        """
                        UPDATE courier
                           SET vehicle_type = :vehicleType,
                               is_available = :isAvailable,
                               updated_at = NOW()
                         WHERE user_id = :userId
                        """)
                .param("vehicleType", vehicleType.name())
                .param("isAvailable", isAvailable)
                .param("userId", userId)
                .update();
        if (updated != 1) {
            return Optional.empty();
        }
        return findById(userId);
    }

    private static Courier mapCourier(ResultSet resultSet) throws SQLException {
        return new Courier(
                resultSet.getLong("user_id"),
                VehicleType.valueOf(resultSet.getString("vehicle_type")),
                resultSet.getBoolean("is_available"),
                JdbcTime.instant(resultSet, "created_at"),
                JdbcTime.instant(resultSet, "updated_at"));
    }
}
