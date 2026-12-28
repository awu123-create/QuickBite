package com.quickbite.modules.auth.internal;

import com.quickbite.modules.auth.AuthUser;
import com.quickbite.platform.session.SessionRole;

/**
 * 数据库认证查询返回的账户记录，包含仅用于密码校验的哈希字段，不绑定固定角色。
 *
 * @param userId 用户 ID
 * @param email 可选联系邮箱；未填写时为 {@code null}
 * @param passwordHash BCrypt 密码哈希
 * @param fullName 用户姓名
 * @param phone 联系电话；可为 {@code null}
 */
public record StoredUser(long userId, String email, String passwordHash, String fullName, String phone) {

    /**
     * 转换为绑定当前会话角色的公开资料快照。
     *
     * @param role 当前会话激活的角色
     * @return 公开用户资料
     */
    public AuthUser toAuthUser(SessionRole role) {
        return new AuthUser(userId, email, fullName, phone, role);
    }
}
