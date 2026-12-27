package com.quickbite.modules.media.internal;

import com.quickbite.platform.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/**
 * 在 multipart 请求进入 Controller 前统一转换上传大小与解析异常。
 */
@RestControllerAdvice
public class MediaUploadExceptionHandler {

    /**
     * @param exception 单文件超过 5 MB 的 multipart 异常
     * @return 400 统一错误信封
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSize(MaxUploadSizeExceededException exception) {
        return error("Image must be at most 5 MB.");
    }

    /**
     * @param exception 其他 multipart 解析异常
     * @return 400 统一错误信封
     */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ApiResponse<Void>> handleMultipart(MultipartException exception) {
        return error("Invalid multipart request.");
    }

    private static ResponseEntity<ApiResponse<Void>> error(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, message));
    }
}
