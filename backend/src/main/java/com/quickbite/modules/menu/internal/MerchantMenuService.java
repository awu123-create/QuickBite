package com.quickbite.modules.menu.internal;

import com.quickbite.modules.media.MediaReferencePolicy;
import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商家菜单分类与菜品管理事务服务。
 */
@Service
class MerchantMenuService {

    private static final int MAX_CATEGORY_NAME_LENGTH = 80;
    private static final int MAX_ITEM_NAME_LENGTH = 120;
    private static final int MAX_DESCRIPTION_LENGTH = 500;
    private static final int MAX_SORT_ORDER = 9999;
    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    private final CustomerMenuService customerMenuService;
    private final MerchantMenuRepository merchantMenuRepository;
    private final MediaReferencePolicy mediaReferencePolicy;

    /**
     * @param customerMenuService 门店菜单只读快照服务
     * @param merchantMenuRepository 商家菜单写仓储
     * @param mediaReferencePolicy 菜品图片受控路径策略
     */
    MerchantMenuService(
            CustomerMenuService customerMenuService,
            MerchantMenuRepository merchantMenuRepository,
            MediaReferencePolicy mediaReferencePolicy) {
        this.customerMenuService = customerMenuService;
        this.merchantMenuRepository = merchantMenuRepository;
        this.mediaReferencePolicy = mediaReferencePolicy;
    }

    /**
     * @param storeId 已授权门店 ID
     * @return 当前门店完整菜单快照
     */
    @Transactional(readOnly = true)
    CustomerMenuView getMenu(long storeId) {
        requirePositiveId(storeId, "storeId");
        return customerMenuService.getMenu(storeId);
    }

    /**
     * @param storeId 已授权门店 ID
     * @param request 新分类请求
     * @return 写入后的完整菜单快照
     */
    @Transactional
    CustomerMenuView createCategory(long storeId, MenuCategoryCreateRequest request) {
        requirePositiveId(storeId, "storeId");
        if (request == null) {
            throw badRequest("Menu category request is required.");
        }
        String name = requireText(request.name(), "name", MAX_CATEGORY_NAME_LENGTH);
        int sortOrder = request.sortOrder() == null ? 0 : requireSortOrder(request.sortOrder());
        if (request.parentId() != null) {
            long parentId = requirePositiveId(request.parentId(), "parentId");
            CustomerMenuView.MenuCategoryView parent = merchantMenuRepository
                    .findCategory(storeId, parentId)
                    .orElseThrow(() -> badRequest("Parent category does not belong to the store."));
            if (parent.parentId() != null) {
                throw badRequest("Menu supports at most two category levels.");
            }
        }
        merchantMenuRepository.createCategory(storeId, name, request.parentId(), sortOrder);
        return customerMenuService.getMenu(storeId);
    }

    /**
     * @param storeId 已授权门店 ID
     * @param categoryId 分类 ID
     * @param request 分类更新请求
     * @return 更新后的完整菜单快照
     */
    @Transactional
    CustomerMenuView updateCategory(long storeId, long categoryId, MenuCategoryUpdateRequest request) {
        requirePositiveId(storeId, "storeId");
        requirePositiveId(categoryId, "categoryId");
        if (request == null) {
            throw badRequest("Menu category update request is required.");
        }
        CustomerMenuView.MenuCategoryView current = requireCategory(storeId, categoryId);
        String name =
                request.name() == null ? current.name() : requireText(request.name(), "name", MAX_CATEGORY_NAME_LENGTH);
        int sortOrder = request.sortOrder() == null ? current.sortOrder() : requireSortOrder(request.sortOrder());
        if (merchantMenuRepository.updateCategory(storeId, categoryId, name, sortOrder) != 1) {
            throw notFound("Menu category not found.");
        }
        return customerMenuService.getMenu(storeId);
    }

    /**
     * @param storeId 已授权门店 ID
     * @param categoryId 分类 ID
     * @return 删除后的完整菜单快照
     */
    @Transactional
    CustomerMenuView deleteCategory(long storeId, long categoryId) {
        requirePositiveId(storeId, "storeId");
        requirePositiveId(categoryId, "categoryId");
        requireCategory(storeId, categoryId);
        if (merchantMenuRepository.hasChildCategories(storeId, categoryId)
                || merchantMenuRepository.hasItems(storeId, categoryId)) {
            throw conflict("Delete child categories and menu items first.");
        }
        try {
            if (merchantMenuRepository.deleteCategory(storeId, categoryId) != 1) {
                throw notFound("Menu category not found.");
            }
        } catch (DataIntegrityViolationException exception) {
            throw conflict("Menu category is still referenced.");
        }
        return customerMenuService.getMenu(storeId);
    }

    /**
     * @param storeId 已授权门店 ID
     * @param request 新菜品请求
     * @return 写入后的完整菜单快照
     */
    @Transactional
    CustomerMenuView createItem(long storeId, MenuItemCreateRequest request) {
        requirePositiveId(storeId, "storeId");
        if (request == null) {
            throw badRequest("Menu item request is required.");
        }
        long categoryId = requirePositiveId(request.categoryId(), "categoryId");
        requireCategory(storeId, categoryId);
        String name = requireText(request.name(), "name", MAX_ITEM_NAME_LENGTH);
        String description = normalizeOptionalText(request.description(), "description", MAX_DESCRIPTION_LENGTH);
        BigDecimal price = requirePrice(request.price());
        String imageUrl = normalizeOptionalImage(storeId, request.imageUrl());
        boolean isAvailable = request.isAvailable() == null || request.isAvailable();
        merchantMenuRepository.createItem(categoryId, name, description, price, imageUrl, isAvailable);
        return customerMenuService.getMenu(storeId);
    }

    /**
     * @param storeId 已授权门店 ID
     * @param itemId 菜品 ID
     * @param request 菜品更新请求
     * @return 更新后的完整菜单快照
     */
    @Transactional
    CustomerMenuView updateItem(long storeId, long itemId, MenuItemUpdateRequest request) {
        requirePositiveId(storeId, "storeId");
        requirePositiveId(itemId, "itemId");
        if (request == null) {
            throw badRequest("Menu item update request is required.");
        }
        CustomerMenuView.StoreMenuItemView current = requireItem(storeId, itemId);
        long categoryId = request.categoryId() == null
                ? current.categoryId()
                : requirePositiveId(request.categoryId(), "categoryId");
        requireCategory(storeId, categoryId);
        String name =
                request.name() == null ? current.name() : requireText(request.name(), "name", MAX_ITEM_NAME_LENGTH);
        String description = request.description() == null
                ? current.description()
                : normalizeOptionalText(request.description(), "description", MAX_DESCRIPTION_LENGTH);
        BigDecimal price = request.price() == null ? current.price() : requirePrice(request.price());
        String imageUrl =
                request.imageUrl() == null ? current.imageUrl() : normalizeOptionalImage(storeId, request.imageUrl());
        boolean isAvailable = request.isAvailable() == null ? current.isAvailable() : request.isAvailable();
        if (merchantMenuRepository.updateItem(
                        storeId, itemId, categoryId, name, description, price, imageUrl, isAvailable)
                != 1) {
            throw notFound("Menu item not found.");
        }
        return customerMenuService.getMenu(storeId);
    }

    /**
     * @param storeId 已授权门店 ID
     * @param itemId 菜品 ID
     * @return 删除后的完整菜单快照
     */
    @Transactional
    CustomerMenuView deleteItem(long storeId, long itemId) {
        requirePositiveId(storeId, "storeId");
        requirePositiveId(itemId, "itemId");
        requireItem(storeId, itemId);
        if (merchantMenuRepository.deleteItem(storeId, itemId) != 1) {
            throw notFound("Menu item not found.");
        }
        return customerMenuService.getMenu(storeId);
    }

    private CustomerMenuView.MenuCategoryView requireCategory(long storeId, long categoryId) {
        return merchantMenuRepository
                .findCategory(storeId, categoryId)
                .orElseThrow(() -> notFound("Menu category not found."));
    }

    private CustomerMenuView.StoreMenuItemView requireItem(long storeId, long itemId) {
        return merchantMenuRepository.findItem(storeId, itemId).orElseThrow(() -> notFound("Menu item not found."));
    }

    private String normalizeOptionalImage(long storeId, String imageUrl) {
        String normalized = normalizeOptionalText(imageUrl, "imageUrl", 255);
        if (normalized == null) {
            return null;
        }
        Optional<String> fileName = mediaReferencePolicy.menuItemFileName(storeId, normalized);
        if (fileName.isEmpty()) {
            throw badRequest("imageUrl must use the controlled current-store media prefix.");
        }
        return normalized;
    }

    private static String requireText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw badRequest(fieldName + " is required.");
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw badRequest(fieldName + " must be at most " + maxLength + " characters.");
        }
        return normalized;
    }

    private static String normalizeOptionalText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw badRequest(fieldName + " must be at most " + maxLength + " characters.");
        }
        return normalized;
    }

    private static BigDecimal requirePrice(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.compareTo(MAX_PRICE) > 0) {
            throw badRequest("price must be greater than 0 and at most 99999999.99.");
        }
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw badRequest("price must have at most two decimal places.");
        }
    }

    private static int requireSortOrder(int value) {
        if (value < 0 || value > MAX_SORT_ORDER) {
            throw badRequest("sortOrder must be between 0 and 9999.");
        }
        return value;
    }

    private static long requirePositiveId(Long value, String fieldName) {
        if (value == null || value <= 0) {
            throw badRequest(fieldName + " must be a positive integer.");
        }
        return value;
    }

    private static void requirePositiveId(long value, String fieldName) {
        if (value <= 0) {
            throw badRequest(fieldName + " must be a positive integer.");
        }
    }

    private static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    private static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, 40400, message);
    }

    private static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, 40900, message);
    }
}
