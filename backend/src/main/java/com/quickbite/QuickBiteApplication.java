package com.quickbite;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

/**
 * QuickBite 后端应用入口，统一设置项目运行时时区并启动 Spring Boot。
 */
@SpringBootApplication
public class QuickBiteApplication {

    /**
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        SpringApplication.run(QuickBiteApplication.class, args);
    }
}
