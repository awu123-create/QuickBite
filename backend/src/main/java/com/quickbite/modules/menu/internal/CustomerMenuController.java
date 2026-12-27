package com.quickbite.modules.menu.internal;

import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 顾客门店菜单接口。
 */
@RestController
@RequestMapping("/api/stores")
public class CustomerMenuController {

    private final CustomerMenuService customerMenuService;

    /**
     * @param customerMenuService 顾客菜单服务
     */
    public CustomerMenuController(CustomerMenuService customerMenuService) {
        this.customerMenuService = customerMenuService;
    }

    /**
     * 获取指定门店的分类与商品状态。
     *
     * @param storeId 门店 ID
     * @return 门店菜单
     */
    @GetMapping("/{storeId}/menu")
    public ApiResponse<CustomerMenuView> getMenu(@PathVariable long storeId) {
        return ApiResponse.ok(customerMenuService.getMenu(storeId));
    }

    /**
     * 将业务与路径参数异常转换为统一错误信封。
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
     * 将非法门店 ID 转换为 400 错误信封。
     *
     * @param exception 路径参数解析异常
     * @return 400 错误响应
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidPath(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }
}
