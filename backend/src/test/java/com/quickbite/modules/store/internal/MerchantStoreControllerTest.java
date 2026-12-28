/*
 * 测试数据：
 * - 已登录商家会话对应用户 2，拥有门店 1 "Central Kitchen" 与门店 2 "Riverside"。
 * - POST 新门店请求为 East Branch / Shanghai / 100 East Road / 021-55501000 / 09:00-21:00。
 * - 未登录场景由 AuthService 抛出 401/40100；非法门店请求由服务抛出 400/40000。
 *
 * 期望结果：
 * - GET /api/merchant/stores 返回当前商家的门店列表。
 * - POST /api/merchant/stores 返回 201，并把请求字段完整交给服务。
 * - 未登录返回 401，服务参数错误返回 400，且均不产生成功响应。
 * - 共运行 4 个测试，期望 4 个通过。
 *
 * 测试过程：
 * 1. 使用 @WebMvcTest 加载 MerchantStoreController，替换 AuthService 与业务服务。
 * 2. 准备 MockHttpSession，通过 MockMvc 发送查询和创建请求。
 * 3. 断言 HTTP 状态、统一信封、服务调用与请求字段。
 */
package com.quickbite.modules.store.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.platform.api.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证商家多门店接口路由、会话鉴权、创建请求和错误映射。
 */
@WebMvcTest(MerchantStoreController.class)
class MerchantStoreControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private MerchantStoreService merchantStoreService;

    /** 查询门店必须使用当前会话商家并返回授权门店列表。 */
    @Test
    void listsStoresForSignedInMerchant() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        when(merchantStoreService.listStores(2L))
                .thenReturn(List.of(store(1L, "Central Kitchen"), store(2L, "Riverside")));

        mockMvc.perform(get("/api/merchant/stores").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].storeId").value(1))
                .andExpect(jsonPath("$.data[1].name").value("Riverside"));

        verify(merchantStoreService).listStores(2L);
    }

    /** 新增门店必须返回 201 并完整传递请求字段。 */
    @Test
    void createsStoreForSignedInMerchant() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        when(merchantStoreService.createStore(eq(2L), any(MerchantStoreCreateRequest.class)))
                .thenReturn(store(9L, "East Branch"));

        mockMvc.perform(
                        post("/api/merchant/stores")
                                .session(session)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "name": "East Branch",
                                  "city": "Shanghai",
                                  "address": "100 East Road",
                                  "phone": "021-55501000",
                                  "openingHours": "09:00-21:00"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.storeId").value(9));

        ArgumentCaptor<MerchantStoreCreateRequest> captor = ArgumentCaptor.forClass(MerchantStoreCreateRequest.class);
        verify(merchantStoreService).createStore(eq(2L), captor.capture());
        assertEquals("East Branch", captor.getValue().name());
        assertEquals("Shanghai", captor.getValue().city());
        assertEquals("100 East Road", captor.getValue().address());
        assertEquals("021-55501000", captor.getValue().phone());
        assertEquals("09:00-21:00", captor.getValue().openingHours());
    }

    /** 未登录访问门店管理必须返回 401 错误信封。 */
    @Test
    void mapsUnauthenticatedMerchantTo401() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(get("/api/merchant/stores").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));

        verifyNoInteractions(merchantStoreService);
    }

    /** 门店业务参数错误必须返回 400。 */
    @Test
    void mapsInvalidStoreRequestTo400() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        when(merchantStoreService.createStore(eq(2L), any(MerchantStoreCreateRequest.class)))
                .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, 40000, "city is required."));

        mockMvc.perform(post("/api/merchant/stores")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"East Branch\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));
    }

    private static MerchantStoreView store(long storeId, String name) {
        return new MerchantStoreView(
                storeId,
                name,
                "Chinese",
                "Neighborhood kitchen",
                null,
                "Shanghai",
                "100 East Road",
                "021-55501000",
                "09:00-21:00",
                true);
    }
}
