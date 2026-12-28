package com.quickbite.modules.store.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 当前商家账号的多门店查询与新增接口。
 */
@RestController
@RequestMapping("/api/merchant/stores")
public class MerchantStoreController {

    private final AuthService authService;
    private final MerchantStoreService merchantStoreService;

    /**
     * @param authService 会话认证服务
     * @param merchantStoreService 商家门店业务服务
     */
    public MerchantStoreController(AuthService authService, MerchantStoreService merchantStoreService) {
        this.authService = authService;
        this.merchantStoreService = merchantStoreService;
    }

    /**
     * 查询当前登录商家账号拥有的全部门店。
     *
     * @param request 当前 HTTP 请求
     * @return 授权门店列表
     */
    @GetMapping
    public ApiResponse<List<MerchantStoreView>> listStores(HttpServletRequest request) {
        long merchantId = authService.requireMerchantId(request.getSession(false));
        return ApiResponse.ok(merchantStoreService.listStores(merchantId));
    }

    /**
     * 为当前登录商家账号新增门店。
     *
     * @param body 新门店资料
     * @param request 当前 HTTP 请求
     * @return 创建后的门店资料
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MerchantStoreView> createStore(
            @RequestBody(required = false) MerchantStoreCreateRequest body, HttpServletRequest request) {
        long merchantId = authService.requireMerchantId(request.getSession(false));
        return ApiResponse.ok(merchantStoreService.createStore(merchantId, body));
    }

    /**
     * 将鉴权与门店业务异常转换为统一错误信封。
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
     * @param exception 请求解析异常
     * @return 400 错误信封
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(Exception exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }
}
