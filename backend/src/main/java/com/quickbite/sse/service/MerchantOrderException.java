package com.quickbite.sse.service;

import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;

/**
 * 商家订单接口可预期的业务异常，携带对外 HTTP 状态与稳定业务错误码。
 */
public final class MerchantOrderException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    @NonNull
    private final HttpStatus status;
    private final int code;

    private MerchantOrderException(@NonNull HttpStatus status, int code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    /**
     * @return 对外 HTTP 状态
     */
    @NonNull
    public HttpStatus status() {
        return status;
    }

    /**
     * @return 非零业务错误码
     */
    public int code() {
        return code;
    }

    /**
     * @param message 可读错误信息
     * @return 400 参数错误
     */
    public static MerchantOrderException badRequest(String message) {
        return new MerchantOrderException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    /**
     * @param message 可读错误信息
     * @return 404 资源不存在错误
     */
    public static MerchantOrderException notFound(String message) {
        return new MerchantOrderException(HttpStatus.NOT_FOUND, 40400, message);
    }

    /**
     * @param message 可读错误信息
     * @return 409 状态或并发冲突错误
     */
    public static MerchantOrderException conflict(String message) {
        return new MerchantOrderException(HttpStatus.CONFLICT, 40900, message);
    }
}
