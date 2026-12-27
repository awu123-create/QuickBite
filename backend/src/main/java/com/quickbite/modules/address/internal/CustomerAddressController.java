package com.quickbite.modules.address.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 当前顾客地址簿 REST 接口。
 */
@RestController
@RequestMapping("/api/addresses")
public class CustomerAddressController {

    private final AuthService authService;
    private final CustomerAddressService customerAddressService;

    /**
     * @param authService 会话认证服务
     * @param customerAddressService 地址簿服务
     */
    public CustomerAddressController(AuthService authService, CustomerAddressService customerAddressService) {
        this.authService = authService;
        this.customerAddressService = customerAddressService;
    }

    /**
     * 获取当前顾客的全部地址。
     *
     * @param request 当前请求
     * @return 地址列表
     */
    @GetMapping
    public ApiResponse<List<CustomerAddressView>> list(HttpServletRequest request) {
        long userId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerAddressService.list(userId));
    }

    /**
     * 新增当前顾客地址。
     *
     * @param body 新增请求
     * @param request 当前请求
     * @return 新地址
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CustomerAddressView> create(
            @RequestBody(required = false) CustomerAddressCreateRequest body, HttpServletRequest request) {
        long userId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerAddressService.create(userId, body));
    }

    /**
     * 部分更新当前顾客地址。
     *
     * @param addressId 地址 ID
     * @param body 更新请求
     * @param request 当前请求
     * @return 更新后的地址
     */
    @PatchMapping("/{addressId}")
    public ApiResponse<CustomerAddressView> update(
            @PathVariable long addressId,
            @RequestBody(required = false) CustomerAddressUpdateRequest body,
            HttpServletRequest request) {
        long userId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerAddressService.update(userId, addressId, body));
    }

    /**
     * 删除当前顾客地址并返回剩余列表。
     *
     * @param addressId 地址 ID
     * @param request 当前请求
     * @return 删除后的地址列表
     */
    @DeleteMapping("/{addressId}")
    public ApiResponse<List<CustomerAddressView>> delete(@PathVariable long addressId, HttpServletRequest request) {
        long userId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerAddressService.delete(userId, addressId));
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
     * 将畸形 JSON 请求体转换为 400 错误信封。
     *
     * @param exception 请求体解析异常
     * @return 400 错误响应
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleMalformedRequest(HttpMessageNotReadableException exception) {
        return badRequestResponse();
    }

    /**
     * 将非法路径参数转换为 400 错误信封。
     *
     * @param exception 路径参数解析异常
     * @return 400 错误响应
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidPath(MethodArgumentTypeMismatchException exception) {
        return badRequestResponse();
    }

    private static ResponseEntity<ApiResponse<Void>> badRequestResponse() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }
}
