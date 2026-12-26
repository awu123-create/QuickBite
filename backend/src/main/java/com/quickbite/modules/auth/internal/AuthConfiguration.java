package com.quickbite.modules.auth.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 认证模块密码哈希配置，使用与种子数据一致的 BCrypt 算法。
 */
@Configuration
public class AuthConfiguration {

    /**
     * 提供 BCrypt 密码编码器，供登录校验与注册哈希复用。
     *
     * @return BCrypt 密码编码器
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
