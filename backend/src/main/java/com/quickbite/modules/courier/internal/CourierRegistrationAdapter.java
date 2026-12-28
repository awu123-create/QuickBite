package com.quickbite.modules.courier.internal;

import com.quickbite.modules.auth.CourierRegistrationPort;
import com.quickbite.modules.courier.VehicleType;
import org.springframework.stereotype.Component;

/**
 * 实现认证模块的骑手注册端口，在本模块内写入 {@code courier} 表以保持写表归属。
 */
@Component
class CourierRegistrationAdapter implements CourierRegistrationPort {

    private final CourierRepository courierRepository;

    /**
     * @param courierRepository 骑手档案持久化仓储
     */
    CourierRegistrationAdapter(CourierRepository courierRepository) {
        this.courierRepository = courierRepository;
    }

    /** {@inheritDoc} */
    @Override
    public boolean hasCourier(long userId) {
        return courierRepository.findById(userId).isPresent();
    }

    /** {@inheritDoc} */
    @Override
    public void createCourier(long userId, String vehicleType, boolean isAvailable) {
        VehicleType parsedVehicleType;
        try {
            parsedVehicleType = VehicleType.valueOf(vehicleType);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported vehicle type.", exception);
        }
        courierRepository.create(userId, parsedVehicleType, isAvailable);
    }
}
