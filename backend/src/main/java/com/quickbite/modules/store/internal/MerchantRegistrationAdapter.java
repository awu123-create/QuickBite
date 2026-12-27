package com.quickbite.modules.store.internal;

import com.quickbite.modules.auth.MerchantRegistrationPort;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * 实现认证模块的商家注册端口，在门店模块内部写入首店与授权关系。
 */
@Component
class MerchantRegistrationAdapter implements MerchantRegistrationPort {

    private final StoreRepository storeRepository;

    /**
     * @param storeRepository 门店与授权关系仓储
     */
    MerchantRegistrationAdapter(StoreRepository storeRepository) {
        this.storeRepository = storeRepository;
    }

    /** {@inheritDoc} */
    @Override
    public long createMerchantStore(
            long userId,
            String name,
            String city,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            String phone,
            String openingHours,
            String cuisineType,
            String description) {
        return storeRepository.createWithMerchantOwner(
                userId, name, city, address, latitude, longitude, phone, openingHours, cuisineType, description);
    }
}
