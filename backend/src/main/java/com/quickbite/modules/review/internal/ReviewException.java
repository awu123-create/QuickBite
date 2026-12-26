package com.quickbite.modules.review.internal;

import com.quickbite.platform.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 评价接口可预期的业务异常，携带对外 HTTP 状态与稳定业务错误码。
 */
public final class ReviewException extends ApiException {

    private static final long serialVersionUID = 1L;

    private ReviewException(HttpStatus status, int code, String message) {
        super(status, code, message);
    }

    /**
     * @param message 可读错误信息
     * @return 400 参数错误
     */
    public static ReviewException badRequest(String message) {
        return new ReviewException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    /**
     * @param message 可读错误信息
     * @return 403 非订单所有者错误
     */
    public static ReviewException forbidden(String message) {
        return new ReviewException(HttpStatus.FORBIDDEN, 40300, message);
    }

    /**
     * @param message 可读错误信息
     * @return 404 订单不存在错误
     */
    public static ReviewException notFound(String message) {
        return new ReviewException(HttpStatus.NOT_FOUND, 40400, message);
    }

    /**
     * @param message 可读错误信息
     * @return 409 未送达或重复评价冲突
     */
    public static ReviewException conflict(String message) {
        return new ReviewException(HttpStatus.CONFLICT, 40900, message);
    }
}
