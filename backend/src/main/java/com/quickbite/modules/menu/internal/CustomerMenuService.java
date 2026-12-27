package com.quickbite.modules.menu.internal;

import com.quickbite.platform.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 顾客门店菜单只读服务。
 */
@Service
public class CustomerMenuService {

    private final CustomerMenuRepository customerMenuRepository;

    /**
     * @param customerMenuRepository 顾客菜单查询仓储
     */
    public CustomerMenuService(CustomerMenuRepository customerMenuRepository) {
        this.customerMenuRepository = customerMenuRepository;
    }

    /**
     * 获取指定门店的分类与菜品。
     *
     * @param storeId 门店 ID
     * @return 门店菜单
     */
    @Transactional(readOnly = true)
    public CustomerMenuView getMenu(long storeId) {
        if (storeId <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, 40000, "Invalid storeId.");
        }
        CustomerMenuRepository.StoreHeader store = customerMenuRepository
                .findStore(storeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Store not found."));
        return new CustomerMenuView(
                store.storeId(),
                store.name(),
                store.cuisineType(),
                store.description(),
                store.logoUrl(),
                store.city(),
                store.address(),
                store.phone(),
                store.openingHours(),
                store.isOpen(),
                customerMenuRepository.listCategories(storeId),
                customerMenuRepository.listItems(storeId));
    }
}
