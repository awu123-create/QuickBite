package com.quickbite.modules.courier.internal;

import com.quickbite.modules.courier.VehicleType;
import java.time.Instant;

/**
 * 当前骑手车型、听单状态与在途单数量快照。
 *
 * @param userId 骑手用户 ID
 * @param vehicleType 当前车型
 * @param isAvailable 是否正在听单
 * @param activeOrderCount 尚未送达的在途配送单数量
 * @param createdAt 骑手档案创建时间
 * @param updatedAt 骑手档案最近更新时间
 */
public record CourierProfileView(
        long userId,
        VehicleType vehicleType,
        boolean isAvailable,
        long activeOrderCount,
        Instant createdAt,
        Instant updatedAt) {}
