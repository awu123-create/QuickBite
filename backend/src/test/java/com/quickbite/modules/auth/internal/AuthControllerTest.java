/*
 * 测试数据：
 * - 注册请求体固定为 role=COURIER、vehicleType=EBIKE、email="new@quickbite.test"、
 *   password="secret1234"、fullName="Drew Chen"、phone="13800001003"；服务层返回 created=true 与
 *   SessionUser(42, COURIER)，资料为 AuthUser(42, ..., COURIER)。
 * - 顾客注册返回 SessionUser(45, CUSTOMER)；商家注册提交完整首店字段，返回 SessionUser(44, MERCHANT)。
 * - 已有角色重复注册返回 RegistrationResult(sessionUser, false)，对应 HTTP 200。
 * - 登录请求携带 phone="13800001003"、password="demo1234"、role="COURIER"；错误凭证抛出 401/40100。
 * - /me 使用携带 SessionUser(3, COURIER) 的 MockHttpSession；未登录场景不携带会话。
 *
 * 期望结果：
 * - POST /api/auth/register 新建角色返回 201 并绑定会话；已拥有该角色幂等返回 200 并绑定会话。
 * - 不支持的注册/登录角色或登录缺少 role 返回 400/40000 错误信封且不调用 AuthService。
 * - POST /api/auth/login 携带目标角色成功返回 200 并写入会话；错误凭证返回 401/40100 错误信封。
 * - PATCH /api/auth/me 把完整 SessionUser 传给 updateProfile；/me 返回服务层给出的当前角色资料。
 * - POST /api/auth/logout 返回 200 且原 MockHttpSession 失效；未登录 /me 返回 401/40100。
 * - 共运行 14 个测试，期望 14 个通过。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载 AuthController 与 Spring MVC 基础设施。
 * 2. 使用 Mockito 替身配置 AuthService 返回值或异常。
 * 3. 使用 MockMvc 发送 JSON 请求并断言 HTTP 状态、统一信封、会话属性与失效状态。
 * 本测试不启动数据库，也不执行真实密码校验。
 */
package com.quickbite.modules.auth.internal;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
 * 验证认证接口路由、当前角色会话绑定与统一错误信封契约。
 */
@WebMvcTest(AuthController.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    /** 新骑手注册返回 201 并建立登录会话。 */
    @Test
    void registersCourierAndBindsSession() throws Exception {
        SessionUser sessionUser = new SessionUser(42L, SessionRole.COURIER);
        when(authService.registerCourier("new@quickbite.test", "secret1234", "Drew Chen", "13800001003", "EBIKE"))
                .thenReturn(new AuthService.RegistrationResult(sessionUser, true));
        when(authService.getUser(sessionUser))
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

    /** 新顾客注册返回 201 并绑定顾客会话。 */
    @Test
    void registersCustomerAndBindsSession() throws Exception {
        SessionUser sessionUser = new SessionUser(45L, SessionRole.CUSTOMER);
        when(authService.registerCustomer(null, "secret1234", "Alex Customer", "13800002002"))
                .thenReturn(new AuthService.RegistrationResult(sessionUser, true));
        when(authService.getUser(sessionUser))
                .thenReturn(new AuthUser(45L, null, "Alex Customer", "13800002002", SessionRole.CUSTOMER));

        mockMvc.perform(
                        post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "password": "secret1234",
                                  "fullName": "Alex Customer",
                                  "phone": "13800002002",
                                  "role": "CUSTOMER"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.userId").value(45))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.email").value(nullValue()))
                .andExpect(request().sessionAttribute(SessionKeys.CURRENT_USER, sessionUser));
    }

    /** 商家注册必须传递首店字段并在同一请求内绑定商家会话。 */
    @Test
    void registersMerchantAndBindsSession() throws Exception {
        SessionUser sessionUser = new SessionUser(44L, SessionRole.MERCHANT);
        when(authService.registerMerchant(
                        null,
                        "secret1234",
                        "Merchant Owner",
                        "13800002003",
                        "Test Kitchen",
                        "Shanghai",
                        "100 Test Road",
                        "021-55502000",
                        "09:00-21:00",
                        "Chinese",
                        "Neighborhood kitchen"))
                .thenReturn(new AuthService.RegistrationResult(sessionUser, true));
        when(authService.getUser(sessionUser))
                .thenReturn(new AuthUser(44L, null, "Merchant Owner", "13800002003", SessionRole.MERCHANT));

        mockMvc.perform(
                        post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "password": "secret1234",
                                  "fullName": "Merchant Owner",
                                  "phone": "13800002003",
                                  "role": "MERCHANT",
                                  "storeName": "Test Kitchen",
                                  "storeCity": "Shanghai",
                                  "storeAddress": "100 Test Road",
                                  "storePhone": "021-55502000",
                                  "storeOpeningHours": "09:00-21:00",
                                  "storeCuisineType": "Chinese",
                                  "storeDescription": "Neighborhood kitchen"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("MERCHANT"))
                .andExpect(request().sessionAttribute(SessionKeys.CURRENT_USER, sessionUser));
    }

    /** 已拥有目标角色的重复提交返回 200 并绑定该角色会话。 */
    @Test
    void idempotentRoleRegistrationReturns200AndBindsSession() throws Exception {
        SessionUser sessionUser = new SessionUser(7L, SessionRole.CUSTOMER);
        when(authService.registerCustomer(null, "secret1234", "Different Name", "13800001007"))
                .thenReturn(new AuthService.RegistrationResult(sessionUser, false));
        when(authService.getUser(sessionUser))
                .thenReturn(new AuthUser(7L, null, "Drew Chen", "13800001007", SessionRole.CUSTOMER));

        mockMvc.perform(
                        post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "password": "secret1234",
                                  "fullName": "Different Name",
                                  "phone": "13800001007",
                                  "role": "CUSTOMER"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(7))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"))
                .andExpect(request().sessionAttribute(SessionKeys.CURRENT_USER, sessionUser));
    }

    /** 不支持的注册角色必须返回 400 错误信封且不进入服务层。 */
    @Test
    void rejectsUnsupportedRegistrationRole() throws Exception {
        mockMvc.perform(
                        post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "password": "secret1234",
                                  "fullName": "Casey Lin",
                                  "phone": "13900000000",
                                  "role": "ADMIN"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.data").doesNotExist());

        verifyNoInteractions(authService);
    }

    /** 当前用户资料更新必须传递当前会话用户并返回新资料。 */
    @Test
    void updatesCurrentUserProfile() throws Exception {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.COURIER);
        when(authService.requireCurrentUser(any())).thenReturn(sessionUser);
        when(authService.updateProfile(sessionUser, "Drew Chen", "13900001003"))
                .thenReturn(
                        new AuthUser(3L, "courier@quickbite.test", "Drew Chen", "13900001003", SessionRole.COURIER));

        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionKeys.CURRENT_USER, sessionUser);

        mockMvc.perform(patch("/api/auth/me")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Drew Chen\",\"phone\":\"13900001003\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Drew Chen"))
                .andExpect(jsonPath("$.data.phone").value("13900001003"));

        verify(authService).updateProfile(sessionUser, "Drew Chen", "13900001003");
    }

    /** 畸形 JSON 必须在 Controller 层返回 400 错误信封。 */
    @Test
    void mapsMalformedJsonTo400Envelope() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.message").value("Invalid request."));

        verifyNoInteractions(authService);
    }

    /** 携带已拥有角色的正确凭证登录返回 200 并绑定对应角色会话。 */
    @Test
    void logsInAndBindsSession() throws Exception {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.COURIER);
        when(authService.authenticate("13800001003", "demo1234", SessionRole.COURIER))
                .thenReturn(sessionUser);
        when(authService.getUser(sessionUser))
                .thenReturn(
                        new AuthUser(3L, "courier@quickbite.test", "Drew Chen", "13800001003", SessionRole.COURIER));

        mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "phone": "13800001003",
                                  "password": "demo1234",
                                  "role": "COURIER"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(3))
                .andExpect(jsonPath("$.data.role").value("COURIER"))
                .andExpect(request().sessionAttribute(SessionKeys.CURRENT_USER, sessionUser));
    }

    /** 登录缺少目标角色字段时返回 400 且不进入服务层。 */
    @Test
    void rejectsLoginWithoutRole() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800001003\",\"password\":\"demo1234\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        verifyNoInteractions(authService);
    }

    /** 错误凭证登录必须返回 401 错误信封。 */
    @Test
    void mapsInvalidCredentialsTo401Envelope() throws Exception {
        when(authService.authenticate("13800001003", "wrong-pass", SessionRole.COURIER))
                .thenThrow(AuthException.unauthorized("Invalid phone or password."));

        mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "phone": "13800001003",
                                  "password": "wrong-pass",
                                  "role": "COURIER"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Invalid phone or password."));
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

    /** 已登录访问 /me 必须返回当前会话角色的公开资料。 */
    @Test
    void returnsCurrentUserProfile() throws Exception {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.COURIER);
        when(authService.requireCurrentUser(any())).thenReturn(sessionUser);
        when(authService.getUser(sessionUser))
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

        verify(authService).getUser(sessionUser);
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

    /** 非法登录角色字符串返回 400。 */
    @Test
    void rejectsUnsupportedLoginRole() throws Exception {
        mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"phone":"13800001003","password":"demo1234","role":"SUPERADMIN"}
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        verifyNoInteractions(authService);
    }
}
