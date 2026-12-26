/*
 * 测试数据：
 * - 注册请求体固定为 role=COURIER、vehicleType=EBIKE、email="new@quickbite.test"、
 *   password="secret1234"、fullName="Drew Chen"、phone="13800001003"。
 * - AuthService 替身注册成功返回 SessionUser(42, COURIER)，查询资料返回
 *   AuthUser(42, "new@quickbite.test", "Drew Chen", "13800001003", COURIER)。
 * - 登录替身返回 SessionUser(3, COURIER)，资料为 AuthUser(3, "courier@quickbite.test",
 *   "Drew Chen", "13800001003", COURIER)；错误凭证抛出 401/40100 AuthException。
 * - /me 使用携带 SessionUser(3, COURIER) 的 MockHttpSession；未登录场景不携带会话。
 * - 登出请求使用携带 SessionUser(3, COURIER) 的 MockHttpSession。
 *
 * 期望结果：
 * - POST /api/auth/register 返回 201、code=0 与用户资料，并把 SessionUser(42, COURIER) 写入会话。
 * - 非 COURIER 角色注册返回 400/40000 错误信封且不调用 AuthService。
 * - POST /api/auth/login 成功返回 200 并写入会话；错误凭证返回 401/40100 错误信封。
 * - POST /api/auth/logout 返回 200 且原 MockHttpSession 已失效。
 * - GET /api/auth/me 已登录返回 200 与用户资料；未登录返回 401/40100 错误信封。
 * - 共运行 7 个测试，期望 7 个通过。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载 AuthController 与 Spring MVC 基础设施。
 * 2. 使用 Mockito 替身配置 AuthService 返回值或异常。
 * 3. 使用 MockMvc 发送 JSON 请求并断言 HTTP 状态、统一信封、会话属性与失效状态。
 * 本测试不启动数据库，也不执行真实密码校验。
 */
package com.quickbite.modules.auth.internal;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.AuthUser;
import com.quickbite.platform.session.SessionKeys;
import com.quickbite.platform.session.SessionRole;
import com.quickbite.platform.session.SessionUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证认证接口路由、Session 绑定与统一错误信封契约。
 */
@WebMvcTest(AuthController.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    /** 骑手注册必须返回 201 并建立登录会话。 */
    @Test
    void registersCourierAndBindsSession() throws Exception {
        SessionUser sessionUser = new SessionUser(42L, SessionRole.COURIER);
        when(authService.registerCourier("new@quickbite.test", "secret1234", "Drew Chen", "13800001003", "EBIKE"))
                .thenReturn(sessionUser);
        when(authService.getUser(42L))
                .thenReturn(new AuthUser(42L, "new@quickbite.test", "Drew Chen", "13800001003", SessionRole.COURIER));

        mockMvc.perform(
                        post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "email": "new@quickbite.test",
                                  "password": "secret1234",
                                  "fullName": "Drew Chen",
                                  "phone": "13800001003",
                                  "role": "COURIER",
                                  "vehicleType": "EBIKE"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(42))
                .andExpect(jsonPath("$.data.role").value("COURIER"))
                .andExpect(jsonPath("$.data.vehicleType").doesNotExist())
                .andExpect(request().sessionAttribute(SessionKeys.CURRENT_USER, sessionUser));
    }

    /** 非骑手角色注册必须返回 400 错误信封且不进入服务层。 */
    @Test
    void rejectsUnsupportedRegistrationRole() throws Exception {
        mockMvc.perform(
                        post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "email": "merchant@quickbite.test",
                                  "password": "secret1234",
                                  "fullName": "Casey Lin",
                                  "role": "MERCHANT"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.data").doesNotExist());

        verifyNoInteractions(authService);
    }

    /** 正确凭证登录必须返回 200 并绑定当前用户到会话。 */
    @Test
    void logsInAndBindsSession() throws Exception {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.COURIER);
        when(authService.authenticate("courier@quickbite.test", "demo1234")).thenReturn(sessionUser);
        when(authService.getUser(3L))
                .thenReturn(
                        new AuthUser(3L, "courier@quickbite.test", "Drew Chen", "13800001003", SessionRole.COURIER));

        mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "email": "courier@quickbite.test",
                                  "password": "demo1234"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(3))
                .andExpect(jsonPath("$.data.email").value("courier@quickbite.test"))
                .andExpect(request().sessionAttribute(SessionKeys.CURRENT_USER, sessionUser));
    }

    /** 错误凭证登录必须返回 401 错误信封。 */
    @Test
    void mapsInvalidCredentialsTo401Envelope() throws Exception {
        when(authService.authenticate("courier@quickbite.test", "wrong-pass"))
                .thenThrow(AuthException.unauthorized("Invalid email or password."));

        mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "email": "courier@quickbite.test",
                                  "password": "wrong-pass"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Invalid email or password."));
    }

    /** 登出必须使已有会话失效并返回成功信封。 */
    @Test
    void logsOutAndInvalidatesSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.CURRENT_USER, new SessionUser(3L, SessionRole.COURIER));

        mockMvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").doesNotExist());

        assertTrue(session.isInvalid());
    }

    /** 已登录访问 /me 必须返回当前用户公开资料。 */
    @Test
    void returnsCurrentUserProfile() throws Exception {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.COURIER);
        when(authService.requireCurrentUser(any())).thenReturn(sessionUser);
        when(authService.getUser(3L))
                .thenReturn(
                        new AuthUser(3L, "courier@quickbite.test", "Drew Chen", "13800001003", SessionRole.COURIER));

        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.CURRENT_USER, sessionUser);

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(3))
                .andExpect(jsonPath("$.data.fullName").value("Drew Chen"))
                .andExpect(jsonPath("$.data.phone").value("13800001003"))
                .andExpect(jsonPath("$.data.role").value("COURIER"));

        verify(authService).getUser(3L);
    }

    /** 未登录访问 /me 必须返回 401 错误信封。 */
    @Test
    void rejectsUnauthenticatedMeRequest() throws Exception {
        when(authService.requireCurrentUser(any())).thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Login is required."));
    }
}
