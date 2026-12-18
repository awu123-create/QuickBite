package com.quickbite.web;

import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final JdbcClient jdbcClient;

    public HealthController(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Integer result = jdbcClient.sql("SELECT 1").query(Integer.class).single();
        String database = Integer.valueOf(1).equals(result) ? "UP" : "DOWN";

        return Map.of(
                "code", 0,
                "message", "ok",
                "data", Map.of(
                        "status", "UP",
                        "database", database
                )
        );
    }
}
