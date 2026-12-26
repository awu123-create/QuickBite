package com.quickbite.platform.api;

import org.springframework.http.HttpStatus;

/**
 * 跨模块统一的业务异常基类，携带对外 HTTP 状态与稳定业务错误码。
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final HttpStatus status;
    private final int code;

    /**
     * @param status 对外 HTTP 状态
     * @param code 非零业务错误码
     * @param message 可读错误信息
     */
    public ApiException(HttpStatus status, int code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    /**
     * @return 对外 HTTP 状态
     */
    public HttpStatus status() {
        return status;
    }

    /**
     * @return 非零业务错误码
     */
    public int code() {
        return code;
    }
}
