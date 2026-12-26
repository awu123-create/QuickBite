package com.quickbite.platform.api;

/**
 * QuickBite 普通 REST 接口使用的统一响应信封。
 *
 * @param code 业务状态码；成功固定为 {@code 0}，失败为非 {@code 0}
 * @param message 可读状态消息；成功固定为 {@code ok}
 * @param data 业务数据；失败时为 {@code null}
 * @param <T> 业务数据类型
 */
public record ApiResponse<T>(int code, String message, T data) {

    /**
     * @param data 业务数据
     * @param <T> 业务数据类型
     * @return 成功响应信封
     */
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data);
    }

    /**
     * @param code 非零业务状态码
     * @param message 可读错误消息
     * @return 不含业务数据的错误响应信封
     */
    public static ApiResponse<Void> error(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }
}
