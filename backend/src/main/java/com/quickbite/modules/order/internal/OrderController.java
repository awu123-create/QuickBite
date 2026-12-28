package com.quickbite.modules.order.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 当前顾客订单列表接口，避免顾客通过订单 ID 手动查找订单。
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final AuthService authService;
    private final CustomerOrderService customerOrderService;

    /**
     * @param authService 会话认证服务
     * @param customerOrderService 顾客订单查询服务
     */
    public OrderController(AuthService authService, CustomerOrderService customerOrderService) {
        this.authService = authService;
        this.customerOrderService = customerOrderService;
    }

    /**
     * 获取当前登录顾客的全部订单摘要。
     *
     * @param request 当前 HTTP 请求
     * @return 当前顾客订单列表
     */
    @GetMapping
    public ApiResponse<List<CustomerOrderSummaryView>> listOrders(HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerOrderService.listOrders(customerId));
    }

    /**
     * 读取当前顾客在指定门店的结算确认页只读快照。
     *
     * @param storeId 门店 ID
     * @param request 当前 HTTP 请求
     * @return 结算确认页快照
     */
    @GetMapping("/checkout-preview")
    public ApiResponse<CheckoutPreviewView> getCheckoutPreview(@RequestParam long storeId, HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerOrderService.getCheckoutPreview(customerId, storeId));
    }

    /**
     * 获取当前顾客拥有的单笔订单详情。
     *
     * @param orderId 订单 ID
     * @param request 当前 HTTP 请求
     * @return 订单详情
     */
    @GetMapping("/{orderId}")
    public ApiResponse<CustomerOrderDetailView> getOrder(@PathVariable long orderId, HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerOrderService.getOrder(customerId, orderId));
    }

    /**
     * 从当前门店购物车创建待付款订单。
     *
     * @param body 锁单请求
     * @param request 当前 HTTP 请求
     * @return 新订单详情
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CustomerOrderDetailView> createOrder(
            @RequestBody(required = false) CreateOrderRequest body, HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerOrderService.createOrder(customerId, body));
    }

    /**
     * 支付当前顾客的待付款订单。
     *
     * @param orderId 订单 ID
     * @param body 支付请求
     * @param request 当前 HTTP 请求
     * @return 已付款订单详情
     */
    @PostMapping("/{orderId}/pay")
    public ApiResponse<CustomerOrderDetailView> payOrder(
            @PathVariable long orderId,
            @RequestBody(required = false) PayOrderRequest body,
            HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerOrderService.payOrder(customerId, orderId, body));
    }

    /**
     * 取消当前顾客的待付款订单。
     *
     * @param orderId 订单 ID
     * @param request 当前 HTTP 请求
     * @return 已取消订单详情
     */
    @PostMapping("/{orderId}/cancel")
    public ApiResponse<CustomerOrderDetailView> cancelOrder(@PathVariable long orderId, HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerOrderService.cancelOrder(customerId, orderId));
    }

    /**
     * 将认证与订单查询异常转换为统一错误信封。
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
     * 将畸形 JSON 请求体转换为 400 错误信封。
     *
     * @param exception 请求体解析异常
     * @return 400 错误信封
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleMalformedRequest(HttpMessageNotReadableException exception) {
        return badRequest();
    }

    /**
     * 将非法路径参数或缺少查询参数转换为 400 错误信封。
     *
     * @param exception 请求参数异常
     * @return 400 错误信封
     */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(Exception exception) {
        return badRequest();
    }

    private static ResponseEntity<ApiResponse<Void>> badRequest() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }
}
