package com.quickbite.modules.cart.internal;

import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 当前顾客购物车服务。
 */
@Service
public class CartService {

    private final CartRepository cartRepository;

    /**
     * @param cartRepository 购物车仓储
     */
    public CartService(CartRepository cartRepository) {
        this.cartRepository = cartRepository;
    }

    /**
     * 获取当前顾客在指定门店的购物车。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 门店购物车
     */
    @Transactional(readOnly = true)
    public CartView getCart(long userId, long storeId) {
        requirePositive(userId, "userId");
        requirePositive(storeId, "storeId");
        CartRepository.StoreState store = cartRepository
                .findStore(storeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Store not found."));
        List<CartRepository.CartRow> rows = cartRepository.listStoreRows(userId, storeId);
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        int quantity = 0;
        List<CartView.CartItemView> items = new ArrayList<>(rows.size());
        for (CartRepository.CartRow row : rows) {
            BigDecimal lineTotal =
                    row.price().multiply(BigDecimal.valueOf(row.quantity())).setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(lineTotal);
            quantity += row.quantity();
            items.add(new CartView.CartItemView(
                    row.itemId(),
                    row.categoryId(),
                    row.name(),
                    row.description(),
                    row.price(),
                    row.imageUrl(),
                    row.quantity(),
                    lineTotal,
                    row.available()));
        }
        return new CartView(storeId, store.name(), store.isOpen(), List.copyOf(items), subtotal, quantity);
    }

    /**
     * 新增或覆盖菜品数量，并返回所属门店购物车。
     *
     * @param userId 当前顾客用户 ID
     * @param itemId 菜品 ID
     * @param quantity 数量
     * @return 更新后的购物车
     */
    @Transactional
    public CartView setItemQuantity(long userId, long itemId, int quantity) {
        requirePositive(userId, "userId");
        requirePositive(itemId, "itemId");
        if (quantity < 1 || quantity > 99) {
            throw new ApiException(HttpStatus.BAD_REQUEST, 40000, "Quantity must be between 1 and 99.");
        }
        CartRepository.MenuItemState item = cartRepository
                .findMenuItem(itemId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Menu item not found."));
        if (!item.storeOpen()) {
            throw new ApiException(HttpStatus.CONFLICT, 40900, "Store is closed.");
        }
        if (!item.available()) {
            throw new ApiException(HttpStatus.CONFLICT, 40900, "Menu item is unavailable.");
        }
        cartRepository.upsertItem(userId, itemId, quantity);
        return getCart(userId, item.storeId());
    }

    /**
     * 从当前顾客购物车中移除菜品。
     *
     * @param userId 当前顾客用户 ID
     * @param itemId 菜品 ID
     * @return 移除后的购物车
     */
    @Transactional
    public CartView removeItem(long userId, long itemId) {
        requirePositive(userId, "userId");
        requirePositive(itemId, "itemId");
        CartRepository.MenuItemState item = cartRepository
                .findMenuItem(itemId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Menu item not found."));
        if (cartRepository.deleteItem(userId, itemId) != 1) {
            throw new ApiException(HttpStatus.NOT_FOUND, 40400, "Cart item not found.");
        }
        return getCart(userId, item.storeId());
    }

    /**
     * 清空当前顾客在指定门店的全部购物车项，不影响其他门店购物车。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 清空后的门店购物车
     */
    @Transactional
    public CartView clearCart(long userId, long storeId) {
        requirePositive(userId, "userId");
        requirePositive(storeId, "storeId");
        CartRepository.StoreState store = cartRepository
                .findStore(storeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Store not found."));
        cartRepository.clearStoreItems(userId, storeId);
        return new CartView(
                storeId,
                store.name(),
                store.isOpen(),
                List.of(),
                BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY),
                0);
    }

    private static void requirePositive(long value, String fieldName) {
        if (value <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, 40000, "Invalid " + fieldName + ".");
        }
    }
}
