/*
 * 测试数据：
 * - 数据库会话本地时间 2026-12-17T21:40:00，无时区，按 Asia/Shanghai 解释。
 * - 空时间样例为 null。
 * - 本测试不启动 Spring 上下文，不连接数据库。
 *
 * 期望结果：
 * - 上海时间 2026-12-17T21:40:00 转换为 UTC Instant 2026-12-17T13:40:00Z。
 * - null 输入仍映射为 null。
 * - 共运行 1 个测试，期望 1 个通过、0 个失败、0 个错误。
 *
 * 测试过程：
 * 1. 调用 JdbcTime.instant(LocalDateTime) 传入固定上海时间。
 * 2. 断言得到的 UTC Instant 与固定值相等。
 * 3. 传入 null 并断言返回 null。
 */
package com.quickbite.sse.persistence;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 验证 MySQL DATETIME 转换为领域 Instant 时严格遵守 Asia/Shanghai 时区。
 */
class JdbcTimeTest {

    /** 上海本地时间必须正确转换为 UTC Instant，空值保持为空。 */
    @Test
    void databaseDatetimeUsesProjectTimezone() {
        assertEquals(
                Instant.parse("2026-12-17T13:40:00Z"),
                JdbcTime.instant(LocalDateTime.of(2026, 12, 17, 21, 40))
        );
        assertNull(JdbcTime.instant((LocalDateTime) null));
    }
}
