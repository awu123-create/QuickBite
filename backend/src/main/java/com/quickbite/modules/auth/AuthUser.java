package com.quickbite.modules.auth;

import com.quickbite.platform.session.SessionRole;

/**
 * 当前登录用户的公开资料快照，对应 {@code app_user} 表且不包含密码哈希。
 *
 * @param userId 用户 ID
 * @param email 登录邮箱，已去除首尾空白并转为小写
 * @param fullName 用户姓名
 * @param phone 联系电话；未填写时为 {@code null}
 * @param role 用户角色
 */
public record AuthUser(long userId, String email, String fullName, String phone, SessionRole role) {}
