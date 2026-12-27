/*
 * 测试数据：
 * - 注册请求体固定为 role=COURIER、vehicleType=EBIKE、email="new@quickbite.test"、
 *   password="secret1234"、fullName="Drew Chen"、phone="13800001003"。
 * - AuthService 替身注册成功返回 SessionUser(42, COURIER)，查询资料返回
 *   AuthUser(42, "new@quickbite.test", "Drew Chen", "13800001003", COURIER)。
 * - 顾客注册返回 SessionUser(45, CUSTOMER)；商家注册提交首店名称、城市、地址、电话、
 *   纬度 31.23、经度 121.47、营业时间、菜系和简介，返回 SessionUser(44, MERCHANT)。
 * - 登录替身返回 SessionUser(3, COURIER)，资料为 AuthUser(3, "courier@quickbite.test",
 *   "Drew Chen", "13800001003", COURIER)；错误凭证抛出 401/40100 AuthException。
 * - /me 使用携带 SessionUser(3, COURIER) 的 MockHttpSession；未登录场景不携带会话。
 * - 顾客与商家注册请求省略 email；登录请求使用 phone="13800001003"。
 * - PATCH /me 提交 fullName="Drew Chen"、phone="13900001003"；畸形 JSON 提交 "{not-json"。
 * - 登出请求使用携带 SessionUser(3, COURIER) 的 MockHttpSession。
 *
 * 期望结果：
 * - POST /api/auth/register 返回 201、code=0 与用户资料，并把 SessionUser(42, COURIER) 写入会话。
 * - CUSTOMER 与 MERCHANT 注册返回 201 并绑定各自会话；商家首店字段完整传给服务层。
 * - 省略邮箱时请求可成功，公开资料中的 email 为 null。
 * - 不支持的 ADMIN 角色与畸形 JSON 返回 400/40000 错误信封且不调用 AuthService。
 * - POST /api/auth/login 成功返回 200 并写入会话；错误凭证返回 401/40100 错误信封。
 * - PATCH /api/auth/me 更新成功返回 200，新手机号传给服务层。
 * - POST /api/auth/logout 返回 200 且原 MockHttpSession 已失效。
 * - GET /api/auth/me 已登录返回 200 与用户资料；未登录返回 401/40100 错误信封。
 * - 共运行 11 个测试，期望 11 个通过。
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
import java.math.BigDecimal;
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

    /** 顾客注册必须返回 201 并绑定顾客会话。 */
    @Test
    void registersCustomerAndBindsSession() throws Exception {
        SessionUser sessionUser = new SessionUser(45L, SessionRole.CUSTOMER);
        when(authService.registerCustomer(null, "secret1234", "Alex Customer", "13800002002"))
                .thenReturn(sessionUser);
        when(authService.getUser(45L))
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
                        new BigDecimal("31.23"),
                        new BigDecimal("121.47"),
                        "021-55502000",
                        "09:00-21:00",
                        "Chinese",
                        "Neighborhood kitchen"))
                .thenReturn(sessionUser);
        when(authService.getUser(44L))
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
                                  "storeLatitude": 31.23,
                                  "storeLongitude": 121.47,
                                  "storePhone": "021-55502000",
                                  "storeOpeningHours": "09:00-21:00",
                                  "storeCuisineType": "Chinese",
                                  "storeDescription": "Neighborhood kitchen"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.userId").value(44))
                .andExpect(jsonPath("$.data.role").value("MERCHANT"))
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

    /** 当前用户资料更新必须传递姓名与新手机号并返回新资料。 */
    @Test
    void updatesCurrentUserProfile() throws Exception {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.COURIER);
        when(authService.requireCurrentUser(any())).thenReturn(sessionUser);
        when(authService.updateProfile(3L, "Drew Chen", "13900001003"))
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

        verify(authService).updateProfile(3L, "Drew Chen", "13900001003");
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

    /** 正确凭证登录必须返回 200 并绑定当前用户到会话。 */
    @Test
    void logsInAndBindsSession() throws Exception {
        SessionUser sessionUser = new SessionUser(3L, SessionRole.COURIER);
        when(authService.authenticate("13800001003", "demo1234")).thenReturn(sessionUser);
        when(authService.getUser(3L))
                .thenReturn(
                        new AuthUser(3L, "courier@quickbite.test", "Drew Chen", "13800001003", SessionRole.COURIER));

        mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "phone": "13800001003",
                                  "password": "demo1234"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(3))
                .andExpect(jsonPath("$.data.phone").value("13800001003"))
                .andExpect(request().sessionAttribute(SessionKeys.CURRENT_USER, sessionUser));
    }

    /** 错误凭证登录必须返回 401 错误信封。 */
    @Test
    void mapsInvalidCredentialsTo401Envelope() throws Exception {
        when(authService.authenticate("13800001003", "wrong-pass"))
                .thenThrow(AuthException.unauthorized("Invalid phone or password."));

        mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "phone": "13800001003",
                                  "password": "wrong-pass"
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
