package com.quickbite.modules.review.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 顾客在订单送达后提交评价与晒图元数据的接口。
 */
@RestController
@RequestMapping("/api/orders/{orderId}/reviews")
public class ReviewController {

    private final AuthService authService;
    private final ReviewService reviewService;

    /**
     * @param authService 会话认证服务
     * @param reviewService 评价事务服务
     */
    public ReviewController(AuthService authService, ReviewService reviewService) {
        this.authService = authService;
        this.reviewService = reviewService;
    }

    /**
     * 提交当前顾客对已送达订单的评价。
     *
     * @param orderId 订单 ID
     * @param body 评价请求
     * @param request 当前 HTTP 请求
     * @return 201 状态下的评价快照
     */
    @PostMapping
    public ResponseEntity<ApiResponse<ReviewView>> createReview(
            @PathVariable long orderId,
            @RequestBody(required = false) ReviewCreateRequest body,
            HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        ReviewView review = reviewService.createReview(customerId, orderId, body);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(review));
    }

    /**
     * 将认证与评价业务异常转换为统一错误信封。
     *
     * @param exception 平台业务异常
     * @return 对应 HTTP 状态与错误信封
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(ApiException exception) {
        return ResponseEntity.status(exception.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(exception.code(), exception.getMessage()));
    }

    /**
     * 将畸形 JSON 或非法路径参数转换为 400 错误信封。
     *
     * @param exception 请求解析异常
     * @return 400 错误信封
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(Exception exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }
}
