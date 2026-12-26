package com.quickbite.modules.auth.internal;

import com.quickbite.modules.auth.AuthUser;
import com.quickbite.platform.session.SessionRole;

/**
 * 数据库认证查询返回的用户记录，包含仅用于密码校验的哈希字段。
 *
 * @param userId 用户 ID
 * @param email 登录邮箱
 * @param passwordHash BCrypt 密码哈希
 * @param fullName 用户姓名
 * @param phone 联系电话；可为 {@code null}
 * @param role 用户角色
 */
public record StoredUser(
        long userId, String email, String passwordHash, String fullName, String phone, SessionRole role) {

    /**
     * 转换为不包含密码哈希的对外资料快照。
     *
     * @return 公开用户资料
     */
    public AuthUser toAuthUser() {
        return new AuthUser(userId, email, fullName, phone, role);
    }
}
