package com.quickbite.modules.cart.internal;

import com.quickbite.modules.cart.CartCheckoutItem;
import com.quickbite.modules.cart.CartCheckoutPort;
import com.quickbite.modules.cart.CartCheckoutSnapshot;
import com.quickbite.platform.api.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 购物车模块向订单事务公开的锁单适配器。
 */
@Component
public class CartCheckoutAdapter implements CartCheckoutPort {

    private final CartRepository cartRepository;

    /**
     * @param cartRepository 购物车仓储
     */
    public CartCheckoutAdapter(CartRepository cartRepository) {
        this.cartRepository = cartRepository;
    }

    /**
     * 锁定并读取指定门店购物车快照。
     *
     * @param userId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 购物车锁单快照
     */
    @Override
    @Transactional
    public CartCheckoutSnapshot lockForCheckout(long userId, long storeId) {
        if (userId <= 0 || storeId <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, 40000, "Invalid checkout scope.");
        }
        CartRepository.StoreState store = cartRepository
                .findStore(storeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, 40400, "Store not found."));
        List<CartCheckoutItem> items = cartRepository.lockStoreRows(userId, storeId).stream()
                .map(row -> new CartCheckoutItem(
                        row.cartItemId(), row.itemId(), row.name(), row.price(), row.quantity(), row.available()))
                .toList();
        return new CartCheckoutSnapshot(storeId, store.isOpen(), items);
    }

    /**
     * 精确删除锁单读取到的购物车行。
     *
     * @param userId 当前顾客用户 ID
     * @param cartItemIds 已锁定购物车行 ID
     */
    @Override
    @Transactional
    public void removeLockedItems(long userId, List<Long> cartItemIds) {
        for (Long cartItemId : cartItemIds) {
            if (cartRepository.deleteLockedItem(userId, cartItemId) != 1) {
                throw new ApiException(HttpStatus.CONFLICT, 40900, "Cart changed during checkout.");
            }
        }
    }
}
