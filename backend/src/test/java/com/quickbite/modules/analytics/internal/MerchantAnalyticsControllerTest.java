/*
 * 测试数据：
 * - 商家会话用户 2，授权门店 1；快照含门店 1、已付款 8 单、营收 510.00、客单价 63.75。
 * - 未登录时 AuthService.requireMerchantId 抛出 401/40100；无门店授权时抛出 403/40300。
 * - 路径参数 storeId="abc" 触发类型转换失败。
 *
 * 期望结果：
 * - 授权商家请求返回 200 与 code=0 信封，完成 requireMerchantId 与 requireMerchantStore 校验。
 * - 快照中的 null 均值与空数组按原样序列化。
 * - 401、403、400 响应返回非 0 错误码信封，且不进入 MerchantAnalyticsService。
 * - 共运行 5 个测试，期望 5 个通过。
 *
 * 测试过程：
 * 1. 使用 @WebMvcTest 加载 MerchantAnalyticsController，并替换 AuthService 与 MerchantAnalyticsService。
 * 2. 通过 MockMvc 构造带/不带会话、合法与非法路径参数的 GET 请求。
 * 3. 断言 HTTP 状态、JSON 字段与服务交互次数。
 */
package com.quickbite.modules.analytics.internal;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证商家经营看板接口的路由、授权顺序与统一信封。
 */
@WebMvcTest(MerchantAnalyticsController.class)
class MerchantAnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private MerchantAnalyticsService analyticsService;

    /** 授权商家获取看板时必须依次校验商家身份与门店授权并返回成功信封。 */
    @Test
    void returnsAuthorizedDashboardSnapshot() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        when(analyticsService.getDashboard(1L)).thenReturn(snapshot(1L, new BigDecimal("63.75"), 6L));

        mockMvc.perform(get("/api/merchant/stores/1/analytics").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("ok"))
                .andExpect(jsonPath("$.data.storeId").value(1))
                .andExpect(jsonPath("$.data.sales.paidOrderCount").value(8))
                .andExpect(jsonPath("$.data.sales.revenue").value(510.0))
                .andExpect(jsonPath("$.data.sales.averageOrderValue").value(63.75));

        verify(authService).requireMerchantStore(2L, 1L);
        verify(analyticsService).getDashboard(1L);
    }

    /** 空门店快照中的 null 客单价与空列表必须原样序列化。 */
    @Test
    void serializesNullableAveragesAndEmptyLists() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(2L);
        when(analyticsService.getDashboard(9L)).thenReturn(snapshot(9L, null, 0L));

        mockMvc.perform(get("/api/merchant/stores/9/analytics").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sales.averageOrderValue").value(nullValue()))
                .andExpect(jsonPath("$.data.trend.averageDeliveryMinutes").value(nullValue()))
                .andExpect(jsonPath("$.data.trend.days").value(hasSize(30)))
                .andExpect(jsonPath("$.data.fullCoverageCustomers").value(hasSize(0)));
    }

    /** 未登录请求必须在进入看板服务前返回 401。 */
    @Test
    void rejectsUnauthenticatedRequest() throws Exception {
        when(authService.requireMerchantId(any())).thenThrow(AuthException.unauthorized("Authentication required."));

        mockMvc.perform(get("/api/merchant/stores/1/analytics"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));

        verifyNoInteractions(analyticsService);
    }

    /** 无门店授权时必须返回 403 且不执行看板查询。 */
    @Test
    void rejectsUnauthorizedStore() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenReturn(99L);
        doThrow(AuthException.forbidden("Store access is denied."))
                .when(authService)
                .requireMerchantStore(99L, 1L);

        mockMvc.perform(get("/api/merchant/stores/1/analytics").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300));

        verify(analyticsService, never()).getDashboard(anyLong());
    }

    /** 非法路径参数类型必须返回 400 且不进入授权或服务调用。 */
    @Test
    void rejectsNonNumericStoreId() throws Exception {
        mockMvc.perform(get("/api/merchant/stores/abc/analytics"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        verify(authService, never()).requireMerchantStore(anyLong(), anyLong());
        verifyNoInteractions(analyticsService);
    }

    private static MerchantAnalyticsSnapshotView snapshot(long storeId, BigDecimal averageOrderValue, long completed) {
        LocalDate asOfDate = LocalDate.of(2026, 12, 28);
        List<MerchantAnalyticsSnapshotView.DailyTrendPoint> days = new ArrayList<>();
        for (int i = 29; i >= 0; i--) {
            days.add(new MerchantAnalyticsSnapshotView.DailyTrendPoint(asOfDate.minusDays(i), 0L, BigDecimal.ZERO));
        }
        return new MerchantAnalyticsSnapshotView(
                storeId,
                asOfDate,
                Instant.parse("2026-12-28T03:00:00Z"),
                new MerchantAnalyticsSnapshotView.SalesSummary(8L, new BigDecimal("510.00"), averageOrderValue),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                new MerchantAnalyticsSnapshotView.DeliveryTrend(
                        List.copyOf(days), completed, completed > 0 ? new BigDecimal("20.7") : null),
                List.of(),
                List.of(),
                new MerchantAnalyticsSnapshotView.AudienceSets(List.of(), List.of(), List.of()),
                List.of(),
                List.of());
    }
}
