package com.quickbite.modules.media.internal;

import com.quickbite.platform.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 媒体上传与读取接口可预期的业务异常。
 */
final class MediaException extends ApiException {

    private static final long serialVersionUID = 1L;

    private MediaException(HttpStatus status, int code, String message) {
        super(status, code, message);
    }

    /**
     * @param message 可读错误信息
     * @return 400 媒体参数错误
     */
    static MediaException badRequest(String message) {
        return new MediaException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    /**
     * @param message 可读错误信息
     * @return 404 图片对象不存在
     */
    static MediaException notFound(String message) {
        return new MediaException(HttpStatus.NOT_FOUND, 40400, message);
    }

    /**
     * @param message 可读错误信息
     * @return 500 对象存储不可用
     */
    static MediaException storageUnavailable(String message) {
        return new MediaException(HttpStatus.INTERNAL_SERVER_ERROR, 50000, message);
    }
}
