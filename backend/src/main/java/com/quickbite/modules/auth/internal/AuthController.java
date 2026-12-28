package com.quickbite.modules.auth.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.AuthUser;
import com.quickbite.platform.api.ApiResponse;
import com.quickbite.platform.session.SessionKeys;
import com.quickbite.platform.session.SessionRole;
import com.quickbite.platform.session.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 账户注册、登录、登出与当前登录用户资料接口。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    /**
     * @param authService 认证服务
     */
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * 注册新账户或向已有手机号补绑角色，并建立指定角色的登录会话。
     *
     * @param request 注册请求体
     * @param httpRequest 当前 HTTP 请求，用于管理 Session
     * @return 新建角色返回 201；已拥有该角色幂等登录返回 200；密码不一致返回 401
     */
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthUser>> register(
            @RequestBody(required = false) RegisterRequest request, HttpServletRequest httpRequest) {
        if (request == null) {
            throw AuthException.badRequest("Registration request is required.");
        }
        SessionRole sessionRole = requireSupportedRole(request.role(), "Unsupported registration role.");
        AuthService.RegistrationResult registration =
                switch (sessionRole) {
                    case CUSTOMER -> authService.registerCustomer(
                            request.email(), request.password(), request.fullName(), request.phone());
                    case COURIER -> authService.registerCourier(
                            request.email(),
                            request.password(),
                            request.fullName(),
                            request.phone(),
                            request.vehicleType());
                    case MERCHANT -> authService.registerMerchant(
                            request.email(),
                            request.password(),
                            request.fullName(),
                            request.phone(),
                            request.storeName(),
                            request.storeCity(),
                            request.storeAddress(),
                            request.storePhone(),
                            request.storeOpeningHours(),
                            request.storeCuisineType(),
                            request.storeDescription());
                };
        SessionUser sessionUser = registration.sessionUser();
        bindSession(httpRequest, sessionUser);
        ApiResponse<AuthUser> body = ApiResponse.ok(authService.getUser(sessionUser));
        if (!registration.created()) {
            return ResponseEntity.ok(body);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    /**
     * 使用手机号、密码与目标角色登录并建立绑定该角色的会话。
     *
     * @param request 登录请求体
     * @param httpRequest 当前 HTTP 请求，用于管理 Session
     * @return 当前用户的公开资料
     */
    @PostMapping("/login")
    public ApiResponse<AuthUser> login(
            @RequestBody(required = false) LoginRequest request, HttpServletRequest httpRequest) {
        if (request == null) {
            throw AuthException.badRequest("Login request is required.");
        }
        SessionRole role = requireSupportedRole(request.role(), "Unsupported login role.");
        SessionUser sessionUser = authService.authenticate(request.phone(), request.password(), role);
        bindSession(httpRequest, sessionUser);
        return ApiResponse.ok(authService.getUser(sessionUser));
    }

    /**
     * 注销当前会话；未登录时也返回成功。
     *
     * @param httpRequest 当前 HTTP 请求
     * @return 不含业务数据的成功信封
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ApiResponse.ok(null);
    }

    /**
     * 返回当前登录用户的公开资料。
     *
     * @param httpRequest 当前 HTTP 请求
     * @return 当前用户资料；未登录返回 401
     */
    @GetMapping("/me")
    public ApiResponse<AuthUser> me(HttpServletRequest httpRequest) {
        SessionUser sessionUser = authService.requireCurrentUser(httpRequest.getSession(false));
        return ApiResponse.ok(authService.getUser(sessionUser));
    }

    /**
     * 更新当前登录用户的姓名和唯一手机号。
     *
     * @param request 资料部分更新请求
     * @param httpRequest 当前 HTTP 请求
     * @return 更新后的公开用户资料
     */
    @PatchMapping("/me")
    public ApiResponse<AuthUser> updateMe(
            @RequestBody(required = false) ProfileUpdateRequest request, HttpServletRequest httpRequest) {
        if (request == null) {
            throw AuthException.badRequest("Profile update request is required.");
        }
        SessionUser sessionUser = authService.requireCurrentUser(httpRequest.getSession(false));
        return ApiResponse.ok(authService.updateProfile(sessionUser, request.fullName(), request.phone()));
    }

    /**
     * 将可预期认证异常转换为统一错误信封。
     *
     * @param exception 认证业务异常
     * @return 对应 HTTP 状态与错误信封
     */
    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(AuthException exception) {
        return ResponseEntity.status(exception.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(exception.code(), exception.getMessage()));
    }

    /**
     * 将畸形 JSON 请求体转换为 400 错误信封。
     *
     * @param exception 请求解析异常
     * @return 400 错误信封
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleMalformedRequest(HttpMessageNotReadableException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }

    private static SessionRole requireSupportedRole(String value, String unsupportedMessage) {
        String role = value == null ? "" : value.trim();
        if (role.isEmpty()) {
            throw AuthException.badRequest("role is required.");
        }
        try {
            return SessionRole.valueOf(role);
        } catch (IllegalArgumentException exception) {
            throw AuthException.badRequest(unsupportedMessage);
        }
    }

    private static void bindSession(HttpServletRequest httpRequest, SessionUser sessionUser) {
        HttpSession existing = httpRequest.getSession(false);
        if (existing != null) {
            existing.invalidate();
        }
        HttpSession session = httpRequest.getSession(true);
        session.setAttribute(SessionKeys.CURRENT_USER, sessionUser);
    }

    /**
     * 三角色注册请求体。
     *
     * @param email 可选联系邮箱
     * @param password 明文密码，长度 8 至 72
     * @param fullName 用户姓名
     * @param phone 唯一登录手机号，必填
     * @param role 注册角色，支持 {@code CUSTOMER}、{@code MERCHANT}、{@code COURIER}
     * @param vehicleType 初始车型，仅 {@code COURIER} 注册时必填
     * @param storeName 首店名称，仅 {@code MERCHANT} 注册时必填
     * @param storeCity 首店城市，仅 {@code MERCHANT} 注册时必填
     * @param storeAddress 首店地址，仅 {@code MERCHANT} 注册时必填
     * @param storePhone 首店联系电话，仅 {@code MERCHANT} 注册时必填
     * @param storeOpeningHours 首店营业时间，仅 {@code MERCHANT} 注册时必填
     * @param storeCuisineType 首店菜系，可选
     * @param storeDescription 首店简介，可选
     */
    record RegisterRequest(
            String email,
            String password,
            String fullName,
            String phone,
            String role,
            String vehicleType,
            String storeName,
            String storeCity,
            String storeAddress,
            String storePhone,
            String storeOpeningHours,
            String storeCuisineType,
            String storeDescription) {}

    /**
     * 手机号密码与目标角色登录请求体。
     *
     * @param phone 唯一登录手机号
     * @param password 明文密码
     * @param role 登录入口选择的角色，账号须已在 {@code user_role} 中拥有该角色
     */
    record LoginRequest(String phone, String password, String role) {}

    /**
     * 当前用户资料部分更新请求。
     *
     * @param fullName 新姓名；省略时保持原值
     * @param phone 新唯一手机号；省略时保持原值，不允许为空
     */
    record ProfileUpdateRequest(String fullName, String phone) {}
}
