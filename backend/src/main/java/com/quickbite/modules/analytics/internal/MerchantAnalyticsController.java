package com.quickbite.modules.analytics.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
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

/**
 * 商家单店经营数据看板 REST 入口，负责会话角色与门店授权校验。
 */
@RestController
@RequestMapping("/api/merchant/stores/{storeId}/analytics")
public class MerchantAnalyticsController {

    private final AuthService authService;
    private final MerchantAnalyticsService analyticsService;

    /**
     * @param authService 会话与商家门店授权服务
     * @param analyticsService 经营看板服务
     */
    public MerchantAnalyticsController(AuthService authService, MerchantAnalyticsService analyticsService) {
        this.authService = authService;
        this.analyticsService = analyticsService;
    }

    /**
     * 获取当前授权门店的完整经营数据看板快照。
     *
     * @param storeId 门店 ID
     * @param request 当前 HTTP 请求
     * @return 统一成功信封包装的看板快照
     */
    @GetMapping
    public ApiResponse<MerchantAnalyticsSnapshotView> getDashboard(
            @PathVariable long storeId, HttpServletRequest request) {
        long merchantId = authService.requireMerchantId(request.getSession(false));
        authService.requireMerchantStore(merchantId, storeId);
        return ApiResponse.ok(analyticsService.getDashboard(storeId));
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
     * 将非法路径参数类型转换为 400 错误信封。
     *
     * @param exception 参数类型异常
     * @return 400 错误信封
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }
}
