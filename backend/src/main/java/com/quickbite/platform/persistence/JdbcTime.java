package com.quickbite.platform.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * MySQL {@code DATETIME} 与领域对象 {@link Instant} 之间的显式转换工具。
 */
public final class JdbcTime {

    private static final ZoneId DATABASE_ZONE = ZoneId.of("Asia/Shanghai");

    private JdbcTime() {}

    /**
     * 按数据库会话时区读取可空时间列并转换为 UTC 时间点。
     *
     * @param resultSet 当前结果集行
     * @param column 数据库时间列名
     * @return UTC 时间点；数据库值为 {@code NULL} 时返回 {@code null}
     * @throws SQLException 读取列失败
     */
    public static Instant instant(ResultSet resultSet, String column) throws SQLException {
        return instant(resultSet.getObject(column, LocalDateTime.class));
    }

    /**
     * 将 MySQL 会话时区下的本地时间转换为 UTC 时间点。
     *
     * @param value 数据库 {@code DATETIME} 值
     * @return UTC 时间点；输入为 {@code null} 时返回 {@code null}
     */
    public static Instant instant(LocalDateTime value) {
        return value == null ? null : value.atZone(DATABASE_ZONE).toInstant();
    }
}
