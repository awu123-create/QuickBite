package com.quickbite.modules.store.internal;

import com.quickbite.platform.api.ApiException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 顾客搜店搜菜服务，负责查询参数规范化与结果组装。
 */
@Service
public class StoreSearchService {

    private final StoreSearchRepository storeSearchRepository;

    /**
     * @param storeSearchRepository 搜店搜菜查询仓储
     */
    public StoreSearchService(StoreSearchRepository storeSearchRepository) {
        this.storeSearchRepository = storeSearchRepository;
    }

    /**
     * 按城市与关键词搜索门店，并附加命中菜品的在售摘要。
     *
     * @param city 可选城市
     * @param keyword 可选关键词
     * @return 门店搜索结果
     */
    @Transactional(readOnly = true)
    public List<StoreSearchView> search(String city, String keyword) {
        String normalizedCity = normalizeOptional(city, 60, "city");
        String normalizedKeyword = normalizeOptional(keyword, 80, "keyword");
        Map<Long, List<StoreSearchDishView>> dishes =
                storeSearchRepository.findMatchingDishes(normalizedCity, normalizedKeyword);
        return storeSearchRepository.searchStores(normalizedCity, normalizedKeyword).stream()
                .map(store -> new StoreSearchView(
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
                        dishes.getOrDefault(store.storeId(), List.of())))
                .toList();
    }

    private static String normalizeOptional(String value, int maxLength, String fieldName) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > maxLength) {
            throw new ApiException(HttpStatus.BAD_REQUEST, 40000, "Invalid " + fieldName + ".");
        }
        return trimmed;
    }
}
