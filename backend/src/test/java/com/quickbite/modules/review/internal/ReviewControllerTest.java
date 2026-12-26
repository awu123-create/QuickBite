/*
 * 测试数据：
 * - 当前会话顾客 1 为订单 1003 提交 rating=5、comment="Great" 与两张受控路径图片。
 * - ReviewService 替身返回 ReviewView(1003, 5, "Great", [uuid-1, uuid-2], createdAt)。
 * - 冲突场景由服务抛出 409/40900；未登录场景由认证服务抛出 401/40100；
 *   畸形 JSON 请求体不进入服务层。
 *
 * 期望结果：
 * - POST /api/orders/1003/reviews 返回 201 与统一成功信封，服务收到完整评价请求。
 * - 冲突映射为 409/40900，未登录映射为 401/40100，畸形 JSON 映射为 400/40000。
 * - 共运行 4 个测试，期望 4 个通过。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载评价 Controller 与 Spring MVC 基础设施。
 * 2. 模拟 AuthService 与 ReviewService 的返回值或异常。
 * 3. 使用 MockMvc 断言 HTTP 状态、JSON 信封和提交到服务的请求字段。
 */
package com.quickbite.modules.review.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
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
 * 验证评价提交路由、顾客鉴权、请求解析与统一错误信封。
 */
@WebMvcTest(ReviewController.class)
class ReviewControllerTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-26T08:30:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private ReviewService reviewService;

    /** 合法评价请求必须返回 201 并把解析后的字段交给服务。 */
    @Test
    void createsReviewThroughCustomerRoute() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(reviewService.createReview(eq(1L), eq(1003L), any(ReviewCreateRequest.class)))
                .thenReturn(reviewView());

        mockMvc.perform(
                        post("/api/orders/1003/reviews")
                                .session(session)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "rating": 5,
                                          "comment": "Great",
                                          "imageUrls": [
                                            "quickbite-media/reviews/2026/12/uuid-1.jpg",
                                            "quickbite-media/reviews/2026/12/uuid-2.jpg"
                                          ]
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderId").value(1003))
                .andExpect(jsonPath("$.data.rating").value(5))
                .andExpect(jsonPath("$.data.imageUrls.length()").value(2));

        ArgumentCaptor<ReviewCreateRequest> requestCaptor = ArgumentCaptor.forClass(ReviewCreateRequest.class);
        verify(reviewService).createReview(eq(1L), eq(1003L), requestCaptor.capture());
        ReviewCreateRequest request = requestCaptor.getValue();
        assertEquals(5, request.rating());
        assertEquals("Great", request.comment());
        assertEquals(2, request.imageUrls().size());
    }

    /** 重复或未送达等业务冲突必须返回 409 错误信封。 */
    @Test
    void mapsReviewConflictTo409Envelope() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(reviewService.createReview(eq(1L), eq(1003L), any(ReviewCreateRequest.class)))
                .thenThrow(ReviewException.conflict("Review already submitted."));

        mockMvc.perform(post("/api/orders/1003/reviews")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900))
                .andExpect(jsonPath("$.message").value("Review already submitted."));
    }

    /** 未登录顾客不得进入评价服务。 */
    @Test
    void mapsAuthenticationFailureTo401Envelope() throws Exception {
        when(authService.requireCustomerId(nullable(HttpSession.class)))
                .thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(post("/api/orders/1003/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Login is required."));

        verifyNoInteractions(reviewService);
    }

    /** 畸形 JSON 必须在 Controller 层返回 400 错误信封。 */
    @Test
    void mapsMalformedJsonTo400Envelope() throws Exception {
        mockMvc.perform(post("/api/orders/1003/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.message").value("Invalid request."));

        verifyNoInteractions(reviewService);
    }

    private static ReviewView reviewView() {
        return new ReviewView(
                1003L,
                5,
                "Great",
                List.of("quickbite-media/reviews/2026/12/uuid-1.jpg", "quickbite-media/reviews/2026/12/uuid-2.jpg"),
                CREATED_AT);
    }
}
