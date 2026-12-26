package com.quickbite.modules.courier.internal;

import org.springframework.http.HttpStatus;

/**
 * 骑手履约接口可预期的业务异常，携带对外 HTTP 状态与稳定业务错误码。
 */
public final class CourierException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final HttpStatus status;
    private final int code;

    private CourierException(HttpStatus status, int code, String message) {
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

    /**
     * @param message 可读错误信息
     * @return 400 参数错误
     */
    public static CourierException badRequest(String message) {
        return new CourierException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    /**
     * @param message 可读错误信息
     * @return 403 非骑手或无权访问错误
     */
    public static CourierException forbidden(String message) {
        return new CourierException(HttpStatus.FORBIDDEN, 40300, message);
    }

    /**
     * @param message 可读错误信息
     * @return 404 资源不存在错误
     */
    public static CourierException notFound(String message) {
        return new CourierException(HttpStatus.NOT_FOUND, 40400, message);
    }

    /**
     * @param message 可读错误信息
     * @return 409 状态或并发冲突错误
     */
    public static CourierException conflict(String message) {
        return new CourierException(HttpStatus.CONFLICT, 40900, message);
    }
}
