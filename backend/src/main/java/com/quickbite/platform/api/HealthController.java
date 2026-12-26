package com.quickbite.platform.api;

import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台健康检查接口，对应 {@code GET /api/health}，用于探活服务与 MySQL 数据库连接状态。
 *
 * <p>通过执行轻量查询 {@code SELECT 1} 判断数据库可达性，返回统一响应信封
 * {@code { code, message, data }}，其中 {@code data} 包含服务状态 {@code status} 与数据库状态 {@code database}。
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    private final JdbcClient jdbcClient;

    /**
     * 构造健康检查控制器。
     *
     * @param jdbcClient 显式 SQL 客户端，用于执行数据库探活查询
     */
    public HealthController(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询服务与数据库健康状态，路径固定为 {@code /api/health}。
     *
     * @return 统一响应信封：{@code code=0}、{@code message="ok"}，{@code data.status} 恒为 {@code UP}，
     *         {@code data.database} 在数据库返回 1 时为 {@code UP}，否则为 {@code DOWN}
     */
    @GetMapping("/health")
    public ApiResponse<Map<String, String>> health() {
        Integer result = jdbcClient.sql("SELECT 1").query(Integer.class).single();
        String database = Integer.valueOf(1).equals(result) ? "UP" : "DOWN";

        return ApiResponse.ok(Map.of("status", "UP", "database", database));
    }
}
