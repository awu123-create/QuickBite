package com.quickbite.modules.delivery.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import com.quickbite.platform.sse.SseHub;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 顾客订单履约追踪快照与订单 SSE 接口。
 */
@RestController
@RequestMapping("/api/orders/{orderId}")
public class OrderTrackingController {

    private final AuthService authService;
    private final OrderTrackingService orderTrackingService;
    private final SseHub sseHub;

    /**
     * @param authService 会话认证服务
     * @param orderTrackingService 顾客履约追踪服务
     * @param sseHub SSE 频道管理器
     */
    public OrderTrackingController(AuthService authService, OrderTrackingService orderTrackingService, SseHub sseHub) {
        this.authService = authService;
        this.orderTrackingService = orderTrackingService;
        this.sseHub = sseHub;
    }

    /**
     * 获取当前顾客订单的履约进度、位置信息与评价资格。
     *
     * @param orderId 订单 ID
     * @param request 当前 HTTP 请求
     * @return 履约追踪快照
     */
    @GetMapping("/tracking")
    public ApiResponse<TrackingSnapshotView> getTracking(@PathVariable long orderId, HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(orderTrackingService.getTracking(customerId, orderId));
    }

    /**
     * 校验订单所有权后建立顾客订单 SSE 连接。
     *
     * @param orderId 订单 ID
     * @param request 当前 HTTP 请求
     * @return SSE 长连接
     */
    @GetMapping(path = "/tracking/event", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamTracking(@PathVariable long orderId, HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        orderTrackingService.getTracking(customerId, orderId);
        return sseHub.subscribe(SseHub.customerOrderChannel(orderId));
    }

    /**
     * 将认证与追踪业务异常转换为统一错误信封。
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
     * 将非法路径参数转换为 400 错误信封。
     *
     * @param exception 路径参数解析异常
     * @return 400 错误信封
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }
}
