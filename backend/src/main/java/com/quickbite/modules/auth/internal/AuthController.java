package com.quickbite.modules.auth.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.AuthUser;
import com.quickbite.platform.api.ApiResponse;
import com.quickbite.platform.session.SessionKeys;
import com.quickbite.platform.session.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 账户注册、登录、登出与当前登录用户资料接口。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String COURIER_ROLE = "COURIER";

    private final AuthService authService;

    /**
     * @param authService 认证服务
     */
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * 注册骑手账户并直接建立登录会话。
     *
     * @param request 注册请求体
     * @param httpRequest 当前 HTTP 请求，用于管理 Session
     * @return 新建用户的公开资料
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthUser> register(
            @RequestBody(required = false) RegisterRequest request, HttpServletRequest httpRequest) {
        if (request == null) {
            throw AuthException.badRequest("Registration request is required.");
        }
        String role = request.role() == null ? "" : request.role().trim();
        if (role.isEmpty()) {
            throw AuthException.badRequest("role is required.");
        }
        if (!COURIER_ROLE.equals(role)) {
            throw AuthException.badRequest("Registration is currently supported for COURIER only.");
        }
        SessionUser sessionUser = authService.registerCourier(
                request.email(), request.password(), request.fullName(), request.phone(), request.vehicleType());
        bindSession(httpRequest, sessionUser);
        return ApiResponse.ok(authService.getUser(sessionUser.userId()));
    }

    /**
     * 使用邮箱与密码登录并建立会话。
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
        SessionUser sessionUser = authService.authenticate(request.email(), request.password());
        bindSession(httpRequest, sessionUser);
        return ApiResponse.ok(authService.getUser(sessionUser.userId()));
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
        return ApiResponse.ok(authService.getUser(sessionUser.userId()));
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
                .body(ApiResponse.error(exception.code(), exception.getMessage()));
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
     * 骑手注册请求体。
     *
     * @param email 登录邮箱
     * @param password 明文密码，长度 8 至 72
     * @param fullName 用户姓名
     * @param phone 联系电话，可选
     * @param role 注册角色，本版本仅支持 {@code COURIER}
     * @param vehicleType 初始车型，仅 {@code COURIER} 注册时必填
     */
    record RegisterRequest(
            String email, String password, String fullName, String phone, String role, String vehicleType) {}

    /**
     * 登录请求体。
     *
     * @param email 登录邮箱
     * @param password 明文密码
     */
    record LoginRequest(String email, String password) {}
}
