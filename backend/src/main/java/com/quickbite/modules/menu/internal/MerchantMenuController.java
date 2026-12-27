package com.quickbite.modules.menu.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 当前授权门店的菜单分类与菜品管理接口。
 */
@RestController
@RequestMapping("/api/merchant/stores/{storeId}/menu")
public class MerchantMenuController {

    private final AuthService authService;
    private final MerchantMenuService merchantMenuService;

    /**
     * @param authService 会话角色与门店授权服务
     * @param merchantMenuService 商家菜单管理服务
     */
    public MerchantMenuController(AuthService authService, MerchantMenuService merchantMenuService) {
        this.authService = authService;
        this.merchantMenuService = merchantMenuService;
    }

    /**
     * 获取当前授权门店完整菜单。
     *
     * @param storeId 门店 ID
     * @param request 当前 HTTP 请求
     * @return 门店完整菜单快照
     */
    @GetMapping
    public ApiResponse<CustomerMenuView> getMenu(@PathVariable long storeId, HttpServletRequest request) {
        requireMerchantStore(request, storeId);
        return ApiResponse.ok(merchantMenuService.getMenu(storeId));
    }

    /**
     * 新增门店分类。
     *
     * @param storeId 门店 ID
     * @param body 分类请求
     * @param request 当前 HTTP 请求
     * @return 写入后的完整菜单快照
     */
    @PostMapping("/categories")
    public ResponseEntity<ApiResponse<CustomerMenuView>> createCategory(
            @PathVariable long storeId,
            @RequestBody(required = false) MenuCategoryCreateRequest body,
            HttpServletRequest request) {
        requireMerchantStore(request, storeId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(merchantMenuService.createCategory(storeId, body)));
    }

    /**
     * 修改门店分类名称或排序。
     *
     * @param storeId 门店 ID
     * @param categoryId 分类 ID
     * @param body 分类更新请求
     * @param request 当前 HTTP 请求
     * @return 更新后的完整菜单快照
     */
    @PatchMapping("/categories/{categoryId}")
    public ApiResponse<CustomerMenuView> updateCategory(
            @PathVariable long storeId,
            @PathVariable long categoryId,
            @RequestBody(required = false) MenuCategoryUpdateRequest body,
            HttpServletRequest request) {
        requireMerchantStore(request, storeId);
        return ApiResponse.ok(merchantMenuService.updateCategory(storeId, categoryId, body));
    }

    /**
     * 物理删除空分类。
     *
     * @param storeId 门店 ID
     * @param categoryId 分类 ID
     * @param request 当前 HTTP 请求
     * @return 删除后的完整菜单快照
     */
    @DeleteMapping("/categories/{categoryId}")
    public ApiResponse<CustomerMenuView> deleteCategory(
            @PathVariable long storeId, @PathVariable long categoryId, HttpServletRequest request) {
        requireMerchantStore(request, storeId);
        return ApiResponse.ok(merchantMenuService.deleteCategory(storeId, categoryId));
    }

    /**
     * 新增门店菜品。
     *
     * @param storeId 门店 ID
     * @param body 菜品请求
     * @param request 当前 HTTP 请求
     * @return 写入后的完整菜单快照
     */
    @PostMapping("/items")
    public ResponseEntity<ApiResponse<CustomerMenuView>> createItem(
            @PathVariable long storeId,
            @RequestBody(required = false) MenuItemCreateRequest body,
            HttpServletRequest request) {
        requireMerchantStore(request, storeId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(merchantMenuService.createItem(storeId, body)));
    }

    /**
     * 修改菜品名称、分类、描述、价格、图片或可售状态。
     *
     * @param storeId 门店 ID
     * @param itemId 菜品 ID
     * @param body 菜品更新请求
     * @param request 当前 HTTP 请求
     * @return 更新后的完整菜单快照
     */
    @PatchMapping("/items/{itemId}")
    public ApiResponse<CustomerMenuView> updateItem(
            @PathVariable long storeId,
            @PathVariable long itemId,
            @RequestBody(required = false) MenuItemUpdateRequest body,
            HttpServletRequest request) {
        requireMerchantStore(request, storeId);
        return ApiResponse.ok(merchantMenuService.updateItem(storeId, itemId, body));
    }

    /**
     * 物理删除菜品；历史订单继续使用下单快照。
     *
     * @param storeId 门店 ID
     * @param itemId 菜品 ID
     * @param request 当前 HTTP 请求
     * @return 删除后的完整菜单快照
     */
    @DeleteMapping("/items/{itemId}")
    public ApiResponse<CustomerMenuView> deleteItem(
            @PathVariable long storeId, @PathVariable long itemId, HttpServletRequest request) {
        requireMerchantStore(request, storeId);
        return ApiResponse.ok(merchantMenuService.deleteItem(storeId, itemId));
    }

    /**
     * 将业务与鉴权异常转换为统一错误信封。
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

    private void requireMerchantStore(HttpServletRequest request, long storeId) {
        long merchantId = authService.requireMerchantId(request.getSession(false));
        authService.requireMerchantStore(merchantId, storeId);
    }
}
