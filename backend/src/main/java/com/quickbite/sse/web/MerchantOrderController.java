package com.quickbite.sse.web;

import com.quickbite.sse.dto.MerchantOrderView;
import com.quickbite.sse.service.MerchantOrderException;
import com.quickbite.sse.service.MerchantOrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 商家门店订单工作台的订单快照、接单备餐与出餐 REST 入口。
 */
@RestController
@RequestMapping("/api/merchant/stores/{storeId}/orders")
public class MerchantOrderController {

    private final MerchantOrderService merchantOrderService;

    /**
     * @param merchantOrderService 商家订单工作台服务
     */
    public MerchantOrderController(MerchantOrderService merchantOrderService) {
        this.merchantOrderService = merchantOrderService;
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
            @PathVariable long storeId,
            @RequestParam(required = false) String status
    ) {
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
    public ApiResponse<MerchantOrderView> acceptOrder(
            @PathVariable long storeId,
            @PathVariable long orderId
    ) {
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
    public ApiResponse<MerchantOrderView> readyOrder(
            @PathVariable long storeId,
            @PathVariable long orderId
    ) {
        return ApiResponse.ok(merchantOrderService.readyOrder(storeId, orderId));
    }

    /**
     * 将可预期业务异常转换为 OpenAPI 约定的错误响应。
     *
     * @param exception 商家订单业务异常
     * @return 对应 HTTP 状态与错误信封
     */
    @ExceptionHandler(MerchantOrderException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(
            MerchantOrderException exception
    ) {
        return ResponseEntity.status(exception.status())
                .body(ApiResponse.error(exception.code(), exception.getMessage()));
    }
}
