/*
 * 测试数据：
 * - V4 种子顾客 1 拥有地址 1（Home，默认）与地址 2（Work）；门店 1、2 均营业。
 * - 门店 1 的 Herb Chicken Rice 单价 32.00、Jasmine Iced Tea 单价 12.00，均可用；门店 2 的 Spicy Beef Noodles 单价 36.00。
 * - 门店 3 的 Yogurt Drink 标记为不可售；关键词 "rice" 可命中门店 1 的三种米饭菜品。
 * - 使用 Spring Boot 完整上下文与真实 MySQL 8.4（Flyway V1-V7）；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - 搜店搜菜返回门店 1 及三个命中菜品，菜单查询保留不可售状态。
 * - 结算预览汇总门店 1 的 3 件菜品与 76.00 总额并推荐默认地址 1；清空门店 1 不影响门店 2 购物车。
 * - 购物车加入 32.00×2 与 12.00×1 后小计 76.00；锁单生成 PENDING_PAYMENT 并清空本店购物车。
 * - 付款写入 CARD、paid_at，并将订单推进至 PAID；第二笔锁单可取消为 CANCELLED。
 * - 显式默认新地址会取消旧默认；删除后可重新提升剩余地址默认。
 * - 测试事务结束回滚；共运行 3 个测试，期望 3 个通过。
 *
 * 测试过程：
 * 1. 启动 Spring Boot，由 Flyway 在全新 MySQL 8.4 库执行 V1-V7。
 * 2. 通过目录、菜单、购物车、结算预览与订单服务完成预览、清空、下单、付款和另一笔未付取消。
 * 3. 通过地址服务完成新增默认地址、修改标签与删除，验证默认地址恢复。
 */
package com.quickbite.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.address.internal.CustomerAddressCreateRequest;
import com.quickbite.modules.address.internal.CustomerAddressService;
import com.quickbite.modules.address.internal.CustomerAddressUpdateRequest;
import com.quickbite.modules.address.internal.CustomerAddressView;
import com.quickbite.modules.cart.internal.CartService;
import com.quickbite.modules.cart.internal.CartView;
import com.quickbite.modules.menu.internal.CustomerMenuService;
import com.quickbite.modules.menu.internal.CustomerMenuView;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.internal.CheckoutPreviewView;
import com.quickbite.modules.order.internal.CreateOrderRequest;
import com.quickbite.modules.order.internal.CustomerOrderDetailView;
import com.quickbite.modules.order.internal.CustomerOrderService;
import com.quickbite.modules.order.internal.PayOrderRequest;
import com.quickbite.modules.store.internal.StoreSearchService;
import com.quickbite.modules.store.internal.StoreSearchView;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 验证搜店菜单、购物车锁单、模拟付款、未付取消与地址簿在真实 MySQL 上的联动。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")
class CustomerOrderingIntegrationTest {

    @Autowired
    private StoreSearchService storeSearchService;

    @Autowired
    private CustomerMenuService customerMenuService;

    @Autowired
    private CustomerAddressService customerAddressService;

    @Autowired
    private CartService cartService;

    @Autowired
    private CustomerOrderService customerOrderService;

    /** 结算预览必须汇总本店购物车与默认地址，清空操作不得影响其他门店购物车。 */
    @Test
    void previewsCheckoutAndClearsOnlyCurrentStoreCart() {
        cartService.setItemQuantity(1L, 1L, 2);
        cartService.setItemQuantity(1L, 3L, 1);
        cartService.setItemQuantity(1L, 6L, 1);

        CheckoutPreviewView preview = customerOrderService.getCheckoutPreview(1L, 1L);

        assertEquals(1L, preview.storeId());
        assertEquals("QuickBite Central Kitchen", preview.storeName());
        assertTrue(preview.storeOpen());
        assertEquals("Shanghai", preview.storeCity());
        assertEquals("18 People Road, Huangpu", preview.storeAddress());
        assertEquals("10:00-22:00", preview.openingHours());
        assertEquals(2, preview.items().size());
        assertEquals(3, preview.totalQuantity());
        assertEquals(0, new BigDecimal("76.00").compareTo(preview.totalAmount()));
        assertFalse(preview.hasUnavailableItems());
        assertEquals(2, preview.addresses().size());
        assertEquals(1L, preview.defaultAddressId());

        CartView cleared = cartService.clearCart(1L, 1L);
        assertTrue(cleared.items().isEmpty());
        assertEquals(0, cleared.totalQuantity());
        assertEquals(0, BigDecimal.ZERO.compareTo(cleared.subtotal()));

        CartView otherStoreCart = cartService.getCart(1L, 2L);
        assertEquals(1, otherStoreCart.items().size());
        assertEquals(0, new BigDecimal("36.00").compareTo(otherStoreCart.subtotal()));
    }

    /** 从搜店到付款及另一笔未付取消的交易链路必须在真实数据库上闭环。 */
    @Test
    void completesCheckoutPaymentAndUnpaidCancellation() {
        List<StoreSearchView> searchResults = storeSearchService.search("Shanghai", "rice");
        StoreSearchView centralKitchen = searchResults.stream()
                .filter(store -> store.storeId() == 1L)
                .findFirst()
                .orElseThrow();
        assertEquals(
                List.of("Herb Chicken Rice", "Black Pepper Beef Rice", "Seasonal Mushroom Rice"),
                centralKitchen.matchingItems().stream().map(item -> item.name()).toList());

        CustomerMenuView unavailableItemMenu = customerMenuService.getMenu(3L);
        assertFalse(unavailableItemMenu.items().stream()
                .filter(item -> item.itemId() == 12L)
                .findFirst()
                .orElseThrow()
                .isAvailable());

        cartService.setItemQuantity(1L, 1L, 2);
        CartView cart = cartService.setItemQuantity(1L, 3L, 1);
        assertEquals(0, new BigDecimal("76.00").compareTo(cart.subtotal()));
        assertEquals(3, cart.totalQuantity());

        CustomerOrderDetailView created =
                customerOrderService.createOrder(1L, new CreateOrderRequest(1L, 1L, "No cilantro"));
        assertEquals(OrderStatus.PENDING_PAYMENT, created.status());
        assertEquals("Alex Morgan", created.contactName());
        assertEquals("88 West Nanjing Road, Apt 602, Shanghai", created.deliveryAddress());
        assertEquals(0, new BigDecimal("76.00").compareTo(created.totalAmount()));
        assertEquals(2, created.items().size());
        assertNull(created.paidAt());
        assertTrue(cartService.getCart(1L, 1L).items().isEmpty());
        assertEquals(
                created.orderId(),
                customerOrderService.listOrders(1L).getFirst().orderId());

        CustomerOrderDetailView paid =
                customerOrderService.payOrder(1L, created.orderId(), new PayOrderRequest("CARD"));
        assertEquals(OrderStatus.PAID, paid.status());
        assertEquals("CARD", paid.paymentMethod());
        assertNotNull(paid.paidAt());

        cartService.setItemQuantity(1L, 3L, 1);
        CustomerOrderDetailView second = customerOrderService.createOrder(1L, new CreateOrderRequest(1L, 2L, null));
        CustomerOrderDetailView cancelled = customerOrderService.cancelOrder(1L, second.orderId());
        assertEquals(OrderStatus.CANCELLED, cancelled.status());
        assertNull(cancelled.paymentMethod());
    }

    /** 地址默认切换、部分更新与物理删除必须保持当前顾客地址簿一致。 */
    @Test
    void maintainsDefaultAddressAcrossCreateUpdateAndDelete() {
        CustomerAddressView created = customerAddressService.create(
                1L,
                new CustomerAddressCreateRequest(
                        "Family", "Alex Morgan", "13800001001", "Shanghai", "9 Test Lane", true));
        assertTrue(created.isDefault());
        assertFalse(findAddress(customerAddressService.list(1L), 1L).isDefault());

        CustomerAddressView updated = customerAddressService.update(
                1L, created.addressId(), new CustomerAddressUpdateRequest("Parents", null, null, null, null, null));
        assertEquals("Parents", updated.label());
        assertTrue(updated.isDefault());

        List<CustomerAddressView> remaining = customerAddressService.delete(1L, created.addressId());
        assertTrue(findAddress(remaining, 1L).isDefault());
        assertFalse(remaining.stream().anyMatch(address -> address.addressId() == created.addressId()));
    }

    private static CustomerAddressView findAddress(List<CustomerAddressView> addresses, long addressId) {
        return addresses.stream()
                .filter(address -> address.addressId() == addressId)
                .findFirst()
                .orElseThrow();
    }
}
