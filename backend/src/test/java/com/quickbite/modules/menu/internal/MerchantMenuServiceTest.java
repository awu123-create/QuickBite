/*
 * 测试数据：
 * - 当前门店 1，一级分类 7（Rice Bowls），菜品 11 原图路径为 null、描述 "Old"、售价 32.00；
 *   同门店合法上传路径为 quickbite-media/items/1/11111111-1111-1111-1111-111111111111.jpg。
 * - 另一门店 2 的图片路径为 quickbite-media/items/2/22222222-2222-2222-2222-222222222222.jpg。
 * - CustomerMenuService、MerchantMenuRepository 使用 Mockito 替身；路径策略为真实 quickbite-media 实例。
 *
 * 期望结果：
 * - 合法一级/二级分类创建写入仓储并返回最新菜单快照；第三级分类返回 400。
 * - 菜品更新可绑定当前门店图片、清除空描述并切换下架；其他门店图片返回 400 且不更新。
 * - 仍有菜品的分类删除返回 409，不执行物理 DELETE。
 * - 共运行 5 个测试，期望 5 个通过。
 *
 * 测试过程：
 * 1. 构造使用替身仓储与真实路径策略的 MerchantMenuService。
 * 2. 分别调用分类新增、菜品更新、越权图片更新和分类删除。
 * 3. 断言返回快照、异常状态/错误码以及仓储调用参数。
 */
package com.quickbite.modules.menu.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.quickbite.modules.media.MediaReferencePolicy;
import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * 验证商家菜单分类层级、菜品图片归属、部分更新和删除冲突规则。
 */
@ExtendWith(MockitoExtension.class)
class MerchantMenuServiceTest {

    private static final String OWN_IMAGE = "quickbite-media/items/1/11111111-1111-1111-1111-111111111111.jpg";
    private static final String FOREIGN_IMAGE = "quickbite-media/items/2/22222222-2222-2222-2222-222222222222.jpg";

    @Mock
    private CustomerMenuService customerMenuService;

    @Mock
    private MerchantMenuRepository merchantMenuRepository;

    private MerchantMenuService merchantMenuService;

    /** 初始化使用真实媒体路径策略的商家菜单服务。 */
    @BeforeEach
    void setUp() {
        merchantMenuService = new MerchantMenuService(
                customerMenuService, merchantMenuRepository, new MediaReferencePolicy("quickbite-media"));
    }

    /** 合法二级分类必须挂载到当前门店的一级分类并返回最新菜单。 */
    @Test
    void createsSecondLevelCategoryAndReturnsSnapshot() {
        CustomerMenuView snapshot = menuSnapshot(null, true);
        when(merchantMenuRepository.findCategory(1L, 7L))
                .thenReturn(Optional.of(new CustomerMenuView.MenuCategoryView(7L, "Rice Bowls", null, 1)));
        when(merchantMenuRepository.createCategory(1L, "Lunch", 7L, 3))
                .thenReturn(new CustomerMenuView.MenuCategoryView(8L, "Lunch", 7L, 3));
        when(customerMenuService.getMenu(1L)).thenReturn(snapshot);

        CustomerMenuView result =
                merchantMenuService.createCategory(1L, new MenuCategoryCreateRequest(" Lunch ", 7L, 3));

        assertEquals(snapshot, result);
        verify(merchantMenuRepository).createCategory(1L, "Lunch", 7L, 3);
    }

    /** 第三级分类必须在写仓储前返回 400。 */
    @Test
    void rejectsThirdLevelCategory() {
        when(merchantMenuRepository.findCategory(1L, 8L))
                .thenReturn(Optional.of(new CustomerMenuView.MenuCategoryView(8L, "Lunch", 7L, 3)));

        ApiException exception = assertThrows(
                ApiException.class,
                () -> merchantMenuService.createCategory(1L, new MenuCategoryCreateRequest("Drinks", 8L, 0)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verify(merchantMenuRepository, never()).createCategory(anyLong(), anyString(), any(), anyInt());
    }

    /** 更新菜品必须绑定当前门店图片、清除空描述并应用下架状态。 */
    @Test
    void updatesItemImageDescriptionAndAvailability() {
        CustomerMenuView.StoreMenuItemView current = item(null, true);
        CustomerMenuView snapshot = menuSnapshot(OWN_IMAGE, false);
        when(merchantMenuRepository.findItem(1L, 11L)).thenReturn(Optional.of(current));
        when(merchantMenuRepository.findCategory(1L, 7L))
                .thenReturn(Optional.of(new CustomerMenuView.MenuCategoryView(7L, "Rice Bowls", null, 1)));
        when(merchantMenuRepository.updateItem(
                        1L, 11L, 7L, "Herb Chicken Rice", null, new BigDecimal("32.00"), OWN_IMAGE, false))
                .thenReturn(1);
        when(customerMenuService.getMenu(1L)).thenReturn(snapshot);

        CustomerMenuView result = merchantMenuService.updateItem(
                1L, 11L, new MenuItemUpdateRequest(null, null, "", null, OWN_IMAGE, false));

        assertEquals(snapshot, result);
        verify(merchantMenuRepository)
                .updateItem(1L, 11L, 7L, "Herb Chicken Rice", null, new BigDecimal("32.00"), OWN_IMAGE, false);
    }

    /** 其他门店图片路径必须返回 400，不能跨门店绑定对象。 */
    @Test
    void rejectsForeignStoreImagePath() {
        when(merchantMenuRepository.findItem(1L, 11L)).thenReturn(Optional.of(item(null, true)));
        when(merchantMenuRepository.findCategory(1L, 7L))
                .thenReturn(Optional.of(new CustomerMenuView.MenuCategoryView(7L, "Rice Bowls", null, 1)));

        ApiException exception = assertThrows(
                ApiException.class,
                () -> merchantMenuService.updateItem(
                        1L, 11L, new MenuItemUpdateRequest(null, null, null, null, FOREIGN_IMAGE, null)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verify(merchantMenuRepository, never())
                .updateItem(anyLong(), anyLong(), anyLong(), anyString(), any(), any(), any(), anyBoolean());
    }

    /** 仍有菜品的分类必须返回 409 且不得执行物理删除。 */
    @Test
    void rejectsDeletingCategoryWithItems() {
        when(merchantMenuRepository.findCategory(1L, 7L))
                .thenReturn(Optional.of(new CustomerMenuView.MenuCategoryView(7L, "Rice Bowls", null, 1)));
        when(merchantMenuRepository.hasChildCategories(1L, 7L)).thenReturn(false);
        when(merchantMenuRepository.hasItems(1L, 7L)).thenReturn(true);

        ApiException exception = assertThrows(ApiException.class, () -> merchantMenuService.deleteCategory(1L, 7L));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verify(merchantMenuRepository, never()).deleteCategory(anyLong(), anyLong());
    }

    private static CustomerMenuView.StoreMenuItemView item(String imageUrl, boolean isAvailable) {
        return new CustomerMenuView.StoreMenuItemView(
                11L, 7L, "Herb Chicken Rice", "Old", new BigDecimal("32.00"), imageUrl, isAvailable);
    }

    private static CustomerMenuView menuSnapshot(String imageUrl, boolean isAvailable) {
        return new CustomerMenuView(
                1L,
                "QuickBite Central Kitchen",
                "Chinese",
                "Dinner",
                null,
                "Shanghai",
                "18 People Road",
                "021-55501001",
                "10:00-22:00",
                true,
                List.of(new CustomerMenuView.MenuCategoryView(7L, "Rice Bowls", null, 1)),
                List.of(item(imageUrl, isAvailable)));
    }
}
