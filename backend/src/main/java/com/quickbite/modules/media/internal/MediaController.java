package com.quickbite.modules.media.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import com.quickbite.platform.storage.StoredObject;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Locale;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * 菜品图片与评价晒图的统一上传和同源读取接口。
 */
@RestController
@RequestMapping("/api/files")
public class MediaController {

    private final AuthService authService;
    private final StorageService storageService;

    /**
     * @param authService 当前会话角色与门店授权服务
     * @param storageService 媒体校验与对象存储服务
     */
    public MediaController(AuthService authService, StorageService storageService) {
        this.authService = authService;
        this.storageService = storageService;
    }

    /**
     * 上传菜品图片或评价晒图，并返回可写入数据库的受控路径。
     *
     * @param purpose 上传用途：{@code MENU_ITEM} 或 {@code REVIEW}
     * @param storeId 菜品图片所属门店 ID；评价晒图不需要
     * @param file 单张不超过 5 MB 的 JPEG、PNG 或 WebP 图片
     * @param request 当前 HTTP 请求
     * @return 201 状态下的受控路径与访问 URL
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<FileUploadView>> upload(
            @RequestParam(required = false) String purpose,
            @RequestParam(required = false) Long storeId,
            @RequestPart("file") MultipartFile file,
            HttpServletRequest request) {
        MediaPurpose mediaPurpose = parsePurpose(purpose);
        FileUploadView uploaded;
        if (mediaPurpose == MediaPurpose.MENU_ITEM) {
            long merchantId = authService.requireMerchantId(request.getSession(false));
            long targetStoreId = requireStoreId(storeId);
            authService.requireMerchantStore(merchantId, targetStoreId);
            uploaded = storageService.storeMenuImage(targetStoreId, file);
        } else {
            authService.requireCustomerId(request.getSession(false));
            uploaded = storageService.storeReviewImage(file);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(uploaded));
    }

    /**
     * 读取门店菜品图片。
     *
     * @param storeId 门店 ID
     * @param fileName 受控文件名
     * @return 图片二进制响应
     */
    @GetMapping("/items/{storeId}/{fileName}")
    public ResponseEntity<byte[]> getMenuItemImage(@PathVariable long storeId, @PathVariable String fileName) {
        return imageResponse(storageService.readMenuItemImage(storeId, fileName));
    }

    /**
     * 读取评价晒图。
     *
     * @param fileName 受控文件名
     * @return 图片二进制响应
     */
    @GetMapping("/reviews/{year}/{month}/{fileName}")
    public ResponseEntity<byte[]> getReviewImage(
            @PathVariable String year, @PathVariable String month, @PathVariable String fileName) {
        return imageResponse(storageService.readReviewImage(year, month, fileName));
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
     * 将缺失文件、非法参数与畸形请求转换为 400 错误信封。
     *
     * @param exception 请求解析异常
     * @return 400 错误信封
     */
    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestPartException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(Exception exception) {
        return error(HttpStatus.BAD_REQUEST, "Invalid request.");
    }

    private static ResponseEntity<byte[]> imageResponse(StoredObject image) {
        return ResponseEntity.ok()
                .cacheControl(
                        CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .contentType(MediaType.parseMediaType(image.contentType()))
                .contentLength(image.size())
                .body(image.content());
    }

    private static ResponseEntity<ApiResponse<Void>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(status.value() * 100, message));
    }

    private static MediaPurpose parsePurpose(String purpose) {
        if (purpose == null || purpose.isBlank()) {
            throw MediaException.badRequest("purpose is required.");
        }
        try {
            return MediaPurpose.valueOf(purpose.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw MediaException.badRequest("Unsupported media purpose.");
        }
    }

    private static long requireStoreId(Long storeId) {
        if (storeId == null || storeId <= 0) {
            throw MediaException.badRequest("storeId is required for menu images.");
        }
        return storeId;
    }
}
