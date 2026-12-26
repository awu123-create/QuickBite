package com.quickbite.modules.delivery.internal;

import com.quickbite.platform.api.ApiResponse;
import com.quickbite.platform.sse.SseHub;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 商家门店订单工作台的订单快照、接单备餐、出餐与 SSE 入口。
 */
@RestController
@RequestMapping("/api/merchant/stores/{storeId}/orders")
public class MerchantOrderController {

    private final MerchantOrderService merchantOrderService;
    private final SseHub sseHub;

    /**
     * @param merchantOrderService 商家订单工作台服务
     * @param sseHub SSE 连接管理器
     */
    public MerchantOrderController(MerchantOrderService merchantOrderService, SseHub sseHub) {
        this.merchantOrderService = merchantOrderService;
        this.sseHub = sseHub;
    }

    /**
     * 获取当前门店的已付款及后续履约状态订单快照。
     *
     * @param storeId 门店 ID
     * @param status 可选订单状态筛选
     * @return 商家订单快照列表
     */
    @GetMapping
    public ApiResponse<List<MerchantOrderView>> listOrders(
            @PathVariable long storeId, @RequestParam(required = false) String status) {
        return ApiResponse.ok(merchantOrderService.listOrders(storeId, status));
    }

    /**
     * 接单备餐：将订单从 {@code PAID} 推进到 {@code PREPARING}。
     *
     * @param storeId 门店 ID
     * @param orderId 订单 ID
     * @return 接单后的订单快照
     */
    @PostMapping("/{orderId}/accept")
    public ApiResponse<MerchantOrderView> acceptOrder(@PathVariable long storeId, @PathVariable long orderId) {
        return ApiResponse.ok(merchantOrderService.acceptOrder(storeId, orderId));
    }

    /**
     * 标记出餐：将订单从 {@code PREPARING} 推进到 {@code READY} 并创建配送单。
     *
     * @param storeId 门店 ID
     * @param orderId 订单 ID
     * @return 出餐后的订单快照
     */
    @PostMapping("/{orderId}/ready")
    public ApiResponse<MerchantOrderView> readyOrder(@PathVariable long storeId, @PathVariable long orderId) {
        return ApiResponse.ok(merchantOrderService.readyOrder(storeId, orderId));
    }

    /**
     * 建立商家门店订单 SSE 连接。
     *
     * @param storeId 门店 ID
     * @return SSE 长连接
     */
    @GetMapping(path = "/event", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamOrders(@PathVariable long storeId) {
        return sseHub.subscribe(SseHub.merchantStoreChannel(storeId));
    }

    /**
     * 将可预期业务异常转换为 OpenAPI 约定的错误响应。
     *
     * @param exception 商家订单业务异常
     * @return 对应 HTTP 状态与错误信封
     */
    @ExceptionHandler(MerchantOrderException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(MerchantOrderException exception) {
        return ResponseEntity.status(exception.status())
                .body(ApiResponse.error(exception.code(), exception.getMessage()));
    }
}
