package com.quickbite.modules.courier.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.delivery.DeliveryState;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import com.quickbite.platform.sse.SseHub;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 骑手资料、听单状态、待抢配送池、抢单取送与骑手 SSE 接口。
 */
@RestController
@RequestMapping("/api/couriers/me")
public class CourierController {

    private final AuthService authService;
    private final CourierService courierService;
    private final SseHub sseHub;

    /**
     * 构造骑手接口控制器。
     *
     * @param authService 会话认证服务
     * @param courierService 骑手履约服务
     * @param sseHub SSE 频道管理器
     */
    public CourierController(AuthService authService, CourierService courierService, SseHub sseHub) {
        this.authService = authService;
        this.courierService = courierService;
        this.sseHub = sseHub;
    }

    /**
     * 获取当前登录骑手资料。
     *
     * @param request 当前 HTTP 请求
     * @return 骑手资料与在途单数量
     */
    @GetMapping
    public ApiResponse<CourierProfileView> getProfile(HttpServletRequest request) {
        return ApiResponse.ok(courierService.getProfile(requireCourierId(request)));
    }

    /**
     * 修改当前骑手车型或听单状态。
     *
     * @param body 可选字段更新请求
     * @param request 当前 HTTP 请求
     * @return 更新后的骑手资料
     */
    @PatchMapping
    public ApiResponse<CourierProfileView> updateProfile(
            @RequestBody(required = false) CourierUpdateRequest body, HttpServletRequest request) {
        long courierId = requireCourierId(request);
        return ApiResponse.ok(courierService.updateProfile(courierId, body));
    }

    /**
     * 获取当前骑手可见的待抢配送池快照。
     *
     * @param request 当前 HTTP 请求
     * @return 待抢配送池列表
     */
    @GetMapping("/delivery-pool")
    public ApiResponse<List<DeliveryPoolItemView>> getDeliveryPool(HttpServletRequest request) {
        return ApiResponse.ok(courierService.getDeliveryPool(requireCourierId(request)));
    }

    /**
     * 订阅所有在线骑手共享的待抢配送池 SSE 流。
     *
     * @param request 当前 HTTP 请求
     * @return SSE 长连接
     */
    @GetMapping(path = "/delivery-pool/event", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamDeliveryPool(HttpServletRequest request) {
        requireCourierId(request);
        return sseHub.subscribe(SseHub.courierPoolChannel());
    }

    /**
     * 获取当前骑手已分配及已完成的订单。
     *
     * @param request 当前 HTTP 请求
     * @return 骑手订单列表
     */
    @GetMapping("/orders")
    public ApiResponse<List<CourierOrderView>> listOrders(HttpServletRequest request) {
        return ApiResponse.ok(courierService.listOrders(requireCourierId(request)));
    }

    /**
     * 原子抢单。
     *
     * @param orderId 订单 ID
     * @param request 当前 HTTP 请求
     * @return 抢单后的配送状态
     */
    @PostMapping("/orders/{orderId}/claim")
    public ApiResponse<DeliveryState> claimDelivery(@PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(courierService.claimDelivery(requireCourierId(request), orderId));
    }

    /**
     * 到店取餐并推进订单进入 {@code DELIVERING}。
     *
     * @param orderId 订单 ID
     * @param request 当前 HTTP 请求
     * @return 取餐后的配送状态
     */
    @PostMapping("/orders/{orderId}/pickup")
    public ApiResponse<DeliveryState> pickupDelivery(@PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(courierService.pickupDelivery(requireCourierId(request), orderId));
    }

    /**
     * 确认送达并推进订单进入 {@code DELIVERED}。
     *
     * @param orderId 订单 ID
     * @param request 当前 HTTP 请求
     * @return 送达后的配送状态
     */
    @PostMapping("/orders/{orderId}/deliver")
    public ApiResponse<DeliveryState> deliverDelivery(@PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(courierService.deliverDelivery(requireCourierId(request), orderId));
    }

    /**
     * 将认证与骑手业务异常转换为统一错误信封。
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

    private long requireCourierId(HttpServletRequest request) {
        return authService.requireCourierId(request.getSession(false));
    }
}
