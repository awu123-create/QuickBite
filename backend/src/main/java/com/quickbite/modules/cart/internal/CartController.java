package com.quickbite.modules.cart.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 当前顾客按门店隔离的购物车 REST 接口。
 */
@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final AuthService authService;
    private final CartService cartService;

    /**
     * @param authService 会话认证服务
     * @param cartService 购物车服务
     */
    public CartController(AuthService authService, CartService cartService) {
        this.authService = authService;
        this.cartService = cartService;
    }

    /**
     * 获取当前顾客在指定门店的购物车。
     *
     * @param storeId 门店 ID
     * @param request 当前请求
     * @return 门店购物车
     */
    @GetMapping
    public ApiResponse<CartView> getCart(@RequestParam long storeId, HttpServletRequest request) {
        long userId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(cartService.getCart(userId, storeId));
    }

    /**
     * 清空当前顾客在指定门店的全部购物车项。
     *
     * @param storeId 门店 ID
     * @param request 当前请求
     * @return 清空后的门店购物车
     */
    @DeleteMapping
    public ApiResponse<CartView> clearCart(@RequestParam long storeId, HttpServletRequest request) {
        long userId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(cartService.clearCart(userId, storeId));
    }

    /**
     * 新增或覆盖购物车菜品数量。
     *
     * @param itemId 菜品 ID
     * @param body 数量请求
     * @param request 当前请求
     * @return 更新后的门店购物车
     */
    @PutMapping("/items/{itemId}")
    public ApiResponse<CartView> setItemQuantity(
            @PathVariable long itemId,
            @RequestBody(required = false) CartItemQuantityRequest body,
            HttpServletRequest request) {
        long userId = authService.requireCustomerId(request.getSession(false));
        if (body == null || body.quantity() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, 40000, "Quantity is required.");
        }
        return ApiResponse.ok(cartService.setItemQuantity(userId, itemId, body.quantity()));
    }

    /**
     * 移除当前顾客购物车中的菜品。
     *
     * @param itemId 菜品 ID
     * @param request 当前请求
     * @return 移除后的门店购物车
     */
    @DeleteMapping("/items/{itemId}")
    public ApiResponse<CartView> removeItem(@PathVariable long itemId, HttpServletRequest request) {
        long userId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(cartService.removeItem(userId, itemId));
    }

    /**
     * 将平台业务异常转换为统一错误信封。
     *
     * @param exception 平台业务异常
     * @return 对应错误响应
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(ApiException exception) {
        return ResponseEntity.status(exception.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(exception.code(), exception.getMessage()));
    }

    /**
     * 将畸形 JSON、参数缺失或类型错误转换为 400 错误信封。
     *
     * @param exception 请求解析异常
     * @return 400 错误响应
     */
    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(Exception exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }

    /**
     * 购物车数量请求体。
     *
     * @param quantity 数量，1 至 99
     */
    record CartItemQuantityRequest(Integer quantity) {}
}
