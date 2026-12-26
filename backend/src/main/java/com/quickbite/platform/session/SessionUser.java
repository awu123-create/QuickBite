package com.quickbite.platform.session;

import java.util.Objects;

/**
 * 保存在 {@code HttpSession} 中的当前登录用户快照。
 *
 * @param userId {@code app_user.user_id} 主键，必须为正数
 * @param role 当前登录用户角色，不允许为 {@code null}
 */
public record SessionUser(long userId, SessionRole role) {

    /**
     * 校验会话用户字段合法性。
     *
     * @param userId 用户 ID
     * @param role 用户角色
     */
    public SessionUser {
        if (userId <= 0) {
            throw new IllegalArgumentException("userId must be positive.");
        }
        Objects.requireNonNull(role, "role must not be null.");
    }
}
