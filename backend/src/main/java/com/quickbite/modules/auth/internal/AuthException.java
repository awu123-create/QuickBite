package com.quickbite.modules.auth.internal;

import com.quickbite.platform.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 认证与鉴权接口可预期的业务异常，携带对外 HTTP 状态与稳定业务错误码。
 */
public final class AuthException extends ApiException {

    private static final long serialVersionUID = 1L;

    private AuthException(HttpStatus status, int code, String message) {
        super(status, code, message);
    }

    /**
     * @param message 可读错误信息
     * @return 400 参数错误
     */
    public static AuthException badRequest(String message) {
        return new AuthException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    /**
     * @param message 可读错误信息
     * @return 401 未登录或凭证无效错误
     */
    public static AuthException unauthorized(String message) {
        return new AuthException(HttpStatus.UNAUTHORIZED, 40100, message);
    }

    /**
     * @param message 可读错误信息
     * @return 403 角色或门店权限不足错误
     */
    public static AuthException forbidden(String message) {
        return new AuthException(HttpStatus.FORBIDDEN, 40300, message);
    }

    /**
     * @param message 可读错误信息
     * @return 409 邮箱重复等资源冲突错误
     */
    public static AuthException conflict(String message) {
        return new AuthException(HttpStatus.CONFLICT, 40900, message);
    }
}
