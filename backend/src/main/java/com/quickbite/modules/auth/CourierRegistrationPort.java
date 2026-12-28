package com.quickbite.modules.auth;

/**
 * 认证模块在骑手自助注册事务中写入骑手档案的跨模块端口。
 *
 * <p>端口由骑手模块实现，保证 {@code courier} 表的写 SQL 仅位于骑手模块，
 * 同时与 {@code app_user} 写入处于同一个本地事务。
 */
public interface CourierRegistrationPort {

    /**
     * 判断指定用户是否已有骑手档案。
     *
     * @param userId {@code app_user.user_id}
     * @return {@code courier} 表已存在该用户行时返回 {@code true}
     */
    boolean hasCourier(long userId);

    /**
     * 为刚创建的用户写入初始骑手档案。
     *
     * @param userId 新创建的 {@code app_user.user_id}
     * @param vehicleType 初始车型名称，仅允许 {@code BICYCLE}、{@code EBIKE}、{@code MOTORCYCLE}
     * @param isAvailable 初始听单状态；新注册骑手默认为 {@code true}
     */
    void createCourier(long userId, String vehicleType, boolean isAvailable);
}
