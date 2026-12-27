/*
 * 测试数据：
 * - 商家会话用户 2，授权门店 1；CustomerMenuView 固定包含一级分类 7 与在售菜品 11。
 * - POST 分类请求 name="Lunch"、parentId=7、sortOrder=3；PATCH 菜品请求切换 isAvailable=false。
 * - 未登录场景由 AuthService 抛出 401/40100；未授权门店由 AuthService 抛出 403/40300。
 *
 * 期望结果：
 * - GET /api/merchant/stores/1/menu 返回 200 与完整菜单，并调用角色和门店授权校验。
 * - POST 分类返回 201；PATCH 菜品返回 200，并把 JSON 字段交给菜单服务。
 * - 未登录与未授权分别返回 401/40100、403/40300，不进入菜单服务。
 * - 共运行 5 个测试，期望 5 个通过。
 *
 * 测试过程：
 * 1. 使用 @WebMvcTest 加载 MerchantMenuController，并替换 AuthService 与 MerchantMenuService。
 * 2. 准备 MockHttpSession 与替身返回的菜单快照。
 * 3. 使用 MockMvc 断言路由、HTTP 状态、JSON 信封和服务交互。
 */
package com.quickbite.modules.menu.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证商家菜单管理路由、商家鉴权与统一响应信封。
 */
@WebMvcTest(MerchantMenuController.class)
class MerchantMenuControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private MerchantMenuService merchantMenuService;

    /** 完整菜单读取必须校验授权门店并返回统一成功信封。 */
    @Test
    void returnsAuthorizedStoreMenu() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        when(merchantMenuService.getMenu(1L)).thenReturn(menuSnapshot());

        mockMvc.perform(get("/api/merchant/stores/1/menu").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.storeId").value(1))
                .andExpect(jsonPath("$.data.categories[0].name").value("Rice Bowls"))
                .andExpect(jsonPath("$.data.items[0].imageUrl").doesNotExist());

        verify(authService).requireMerchantStore(2L, 1L);
    }

    /** 新增分类必须返回 201，并完整传递名称、父分类与排序。 */
    @Test
    void createsCategoryAndReturnsSnapshot() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        when(merchantMenuService.createCategory(eq(1L), any(MenuCategoryCreateRequest.class)))
                .thenReturn(menuSnapshot());

        mockMvc.perform(post("/api/merchant/stores/1/menu/categories")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Lunch\",\"parentId\":7,\"sortOrder\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.storeId").value(1));

        ArgumentCaptor<MenuCategoryCreateRequest> captor = ArgumentCaptor.forClass(MenuCategoryCreateRequest.class);
        verify(merchantMenuService).createCategory(eq(1L), captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals("Lunch", captor.getValue().name());
        org.junit.jupiter.api.Assertions.assertEquals(7L, captor.getValue().parentId());
        org.junit.jupiter.api.Assertions.assertEquals(3, captor.getValue().sortOrder());
    }

    /** 菜品部分更新必须把可售状态传给菜单服务并返回最新菜单。 */
    @Test
    void updatesItemAvailability() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        when(merchantMenuService.updateItem(eq(1L), eq(11L), any(MenuItemUpdateRequest.class)))
                .thenReturn(menuSnapshot());

        mockMvc.perform(patch("/api/merchant/stores/1/menu/items/11")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isAvailable\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        ArgumentCaptor<MenuItemUpdateRequest> captor = ArgumentCaptor.forClass(MenuItemUpdateRequest.class);
        verify(merchantMenuService).updateItem(eq(1L), eq(11L), captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(false, captor.getValue().isAvailable());
    }

    /** 未登录访问菜单管理必须返回 401 错误信封。 */
    @Test
    void mapsUnauthenticatedMerchantTo401() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(get("/api/merchant/stores/1/menu").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));

        verifyNoInteractions(merchantMenuService);
    }

    /** 未授权门店必须返回 403 且不得读取菜单。 */
    @Test
    void mapsUnauthorizedStoreTo403() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        org.mockito.Mockito.doThrow(AuthException.forbidden("Store access is denied."))
                .when(authService)
                .requireMerchantStore(2L, 1L);

        mockMvc.perform(get("/api/merchant/stores/1/menu").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        verifyNoInteractions(merchantMenuService);
    }

    private static CustomerMenuView menuSnapshot() {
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
                List.of(new CustomerMenuView.StoreMenuItemView(
                        11L,
                        7L,
                        "Herb Chicken Rice",
                        "Roasted chicken and rice.",
                        new BigDecimal("32.00"),
                        null,
                        true)));
    }
}
