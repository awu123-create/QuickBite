package com.quickbite.modules.courier.internal;

import com.quickbite.modules.courier.VehicleType;
import java.time.Instant;

/**
 * 骑手档案，对应关系表 {@code courier}。
 *
 * <p>记录骑手的当前车型与听单状态。骑手身份通过 {@code userId} 与用户表共用主键。
 *
 * @param userId 骑手用户 ID，主键，同时关联用户表的主键
 * @param vehicleType 骑手当前使用的车型
 * @param isAvailable 是否处于听单中；{@code true} 表示可以抢单，{@code false} 表示休息中
 * @param createdAt 档案首次创建时间
 * @param updatedAt 档案最近一次更新时间
 */
public record Courier(
        long userId, VehicleType vehicleType, boolean isAvailable, Instant createdAt, Instant updatedAt) {}
