package com.quickbite.modules.auth;

import com.quickbite.platform.session.SessionRole;

/**
 * 当前登录会话的公开资料快照，包含 {@code app_user} 公共字段与本次会话激活的角色，不包含密码哈希。
 *
 * @param userId 用户 ID
 * @param email 可选联系邮箱，已去除首尾空白并转为小写；未填写时为 {@code null}
 * @param fullName 用户姓名
 * @param phone 联系电话；未填写时为 {@code null}
 * @param role 当前会话激活的角色
 */
public record AuthUser(long userId, String email, String fullName, String phone, SessionRole role) {}
