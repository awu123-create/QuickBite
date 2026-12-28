package com.quickbite.modules.store.internal;

import com.quickbite.platform.api.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 当前商家的多门店查询与新增业务服务。
 */
@Service
public class MerchantStoreService {

    private static final int MAX_NAME_LENGTH = 120;
    private static final int MAX_CITY_LENGTH = 60;
    private static final int MAX_ADDRESS_LENGTH = 255;
    private static final int MAX_PHONE_LENGTH = 30;
    private static final int MAX_OPENING_HOURS_LENGTH = 80;
    private static final int MAX_CUISINE_TYPE_LENGTH = 60;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    private final StoreRepository storeRepository;

    /**
     * @param storeRepository 门店与商家门店授权仓储
     */
    public MerchantStoreService(StoreRepository storeRepository) {
        this.storeRepository = storeRepository;
    }

    /**
     * 查询当前商家账号拥有的全部门店。
     *
     * @param merchantId 当前商家用户 ID
     * @return 按首店创建顺序排列的授权门店
     */
    @Transactional(readOnly = true)
    public List<MerchantStoreView> listStores(long merchantId) {
        requirePositiveId(merchantId, "merchantId");
        return storeRepository.listByMerchant(merchantId);
    }

    /**
     * 为当前商家账号新增门店，并在同一事务写入 {@code store} 与 {@code merchant_store}。
     *
     * @param merchantId 当前商家用户 ID
     * @param request 新门店资料
     * @return 创建后的门店资料
     */
    @Transactional
    public MerchantStoreView createStore(long merchantId, MerchantStoreCreateRequest request) {
        requirePositiveId(merchantId, "merchantId");
        if (request == null) {
            throw badRequest("Store request is required.");
        }

        String name = requireBoundedText(request.name(), "name", MAX_NAME_LENGTH);
        String city = requireBoundedText(request.city(), "city", MAX_CITY_LENGTH);
        String address = requireBoundedText(request.address(), "address", MAX_ADDRESS_LENGTH);
        String phone = requireBoundedText(request.phone(), "phone", MAX_PHONE_LENGTH);
        String openingHours = requireBoundedText(request.openingHours(), "openingHours", MAX_OPENING_HOURS_LENGTH);
        String cuisineType =
                normalizeOptionalBoundedText(request.cuisineType(), "cuisineType", MAX_CUISINE_TYPE_LENGTH);
        String description = normalizeOptionalBoundedText(request.description(), "description", MAX_DESCRIPTION_LENGTH);

        long storeId = storeRepository.createWithMerchantOwner(
                merchantId, name, city, address, phone, openingHours, cuisineType, description);
        return storeRepository
                .findByMerchant(merchantId, storeId)
                .orElseThrow(() -> new IllegalStateException("Created store could not be read back."));
    }

    private static void requirePositiveId(long value, String fieldName) {
        if (value <= 0) {
            throw badRequest("Invalid " + fieldName + ".");
        }
    }

    private static String requireBoundedText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw badRequest(fieldName + " is required.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw badRequest(fieldName + " must be at most " + maxLength + " characters.");
        }
        return trimmed;
    }

    private static String normalizeOptionalBoundedText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw badRequest(fieldName + " must be at most " + maxLength + " characters.");
        }
        return trimmed;
    }

    private static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, 40000, message);
    }
}
