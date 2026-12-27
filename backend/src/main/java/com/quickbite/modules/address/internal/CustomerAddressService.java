package com.quickbite.modules.address.internal;

import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 顾客地址簿服务，负责所有权、参数校验与默认地址切换。
 */
@Service
public class CustomerAddressService {

    private final CustomerAddressRepository customerAddressRepository;

    /**
     * @param customerAddressRepository 地址持久化仓储
     */
    public CustomerAddressService(CustomerAddressRepository customerAddressRepository) {
        this.customerAddressRepository = customerAddressRepository;
    }

    /**
     * 查询当前顾客的全部收货地址。
     *
     * @param userId 当前顾客用户 ID
     * @return 地址列表
     */
    @Transactional(readOnly = true)
    public List<CustomerAddressView> list(long userId) {
        requirePositive(userId, "userId");
        return customerAddressRepository.listByUser(userId);
    }

    /**
     * 新增当前顾客地址，并维护唯一默认地址。
     *
     * @param userId 当前顾客用户 ID
     * @param request 新增请求
     * @return 新地址
     */
    @Transactional
    public CustomerAddressView create(long userId, CustomerAddressCreateRequest request) {
        requirePositive(userId, "userId");
        if (request == null) {
            throw badRequest("Address request is required.");
        }
        String label = requiredText(request.label(), 40, "label");
        String recipientName = requiredText(request.recipientName(), 80, "recipientName");
        String recipientPhone = requiredText(request.recipientPhone(), 30, "recipientPhone");
        String city = requiredText(request.city(), 60, "city");
        String addressLine = requiredText(request.addressLine(), 255, "addressLine");
        BigDecimal latitude = requiredCoordinate(request.latitude(), -90, 90, "latitude");
        BigDecimal longitude = requiredCoordinate(request.longitude(), -180, 180, "longitude");
        boolean isDefault = Boolean.TRUE.equals(request.isDefault()) || !customerAddressRepository.hasAny(userId);
        if (isDefault) {
            customerAddressRepository.clearDefaults(userId);
        }
        long addressId = customerAddressRepository.insert(
                userId, label, recipientName, recipientPhone, city, addressLine, latitude, longitude, isDefault);
        return requireOwned(userId, addressId);
    }

    /**
     * 部分更新当前顾客地址。
     *
     * @param userId 当前顾客用户 ID
     * @param addressId 地址 ID
     * @param request 更新请求
     * @return 更新后的地址
     */
    @Transactional
    public CustomerAddressView update(long userId, long addressId, CustomerAddressUpdateRequest request) {
        requirePositive(userId, "userId");
        requirePositive(addressId, "addressId");
        if (request == null) {
            throw badRequest("Address update request is required.");
        }
        CustomerAddressView current = requireOwned(userId, addressId);
        String label = request.label() == null ? current.label() : requiredText(request.label(), 40, "label");
        String recipientName = request.recipientName() == null
                ? current.recipientName()
                : requiredText(request.recipientName(), 80, "recipientName");
        String recipientPhone = request.recipientPhone() == null
                ? current.recipientPhone()
                : requiredText(request.recipientPhone(), 30, "recipientPhone");
        String city = request.city() == null ? current.city() : requiredText(request.city(), 60, "city");
        String addressLine = request.addressLine() == null
                ? current.addressLine()
                : requiredText(request.addressLine(), 255, "addressLine");
        BigDecimal latitude = request.latitude() == null
                ? current.latitude()
                : requiredCoordinate(request.latitude(), -90, 90, "latitude");
        BigDecimal longitude = request.longitude() == null
                ? current.longitude()
                : requiredCoordinate(request.longitude(), -180, 180, "longitude");
        boolean isDefault = request.isDefault() == null ? current.isDefault() : request.isDefault();
        if (isDefault) {
            customerAddressRepository.clearDefaults(userId);
        }
        int updated = customerAddressRepository.update(
                userId,
                addressId,
                label,
                recipientName,
                recipientPhone,
                city,
                addressLine,
                latitude,
                longitude,
                isDefault);
        if (updated != 1) {
            throw notFound();
        }
        return requireOwned(userId, addressId);
    }

    /**
     * 物理删除当前顾客地址，并在删除默认地址后提升最近剩余地址。
     *
     * @param userId 当前顾客用户 ID
     * @param addressId 地址 ID
     * @return 删除后的地址列表
     */
    @Transactional
    public List<CustomerAddressView> delete(long userId, long addressId) {
        requirePositive(userId, "userId");
        requirePositive(addressId, "addressId");
        CustomerAddressView current = requireOwned(userId, addressId);
        if (customerAddressRepository.deleteOwned(userId, addressId) != 1) {
            throw notFound();
        }
        if (current.isDefault()) {
            customerAddressRepository
                    .findLatestOwnedId(userId)
                    .ifPresent(nextAddressId -> customerAddressRepository.markDefault(userId, nextAddressId));
        }
        return customerAddressRepository.listByUser(userId);
    }

    private CustomerAddressView requireOwned(long userId, long addressId) {
        return customerAddressRepository.findOwned(userId, addressId).orElseThrow(CustomerAddressService::notFound);
    }

    private static String requiredText(String value, int maxLength, String fieldName) {
        if (value == null) {
            throw badRequest("Invalid " + fieldName + ".");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw badRequest("Invalid " + fieldName + ".");
        }
        return trimmed;
    }

    private static BigDecimal requiredCoordinate(BigDecimal value, int minimum, int maximum, String fieldName) {
        if (value == null
                || value.compareTo(BigDecimal.valueOf(minimum)) < 0
                || value.compareTo(BigDecimal.valueOf(maximum)) > 0) {
            throw badRequest("Invalid " + fieldName + ".");
        }
        return value.setScale(7, RoundingMode.HALF_UP);
    }

    private static void requirePositive(long value, String fieldName) {
        if (value <= 0) {
            throw badRequest("Invalid " + fieldName + ".");
        }
    }

    private static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, 40400, "Address not found.");
    }
}
