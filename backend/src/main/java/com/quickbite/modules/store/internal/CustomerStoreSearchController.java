package com.quickbite.modules.store.internal;

import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 顾客首页搜店搜菜接口。
 */
@RestController
@RequestMapping("/api/stores")
public class CustomerStoreSearchController {

    private final StoreSearchService storeSearchService;

    /**
     * @param storeSearchService 搜店搜菜服务
     */
    public CustomerStoreSearchController(StoreSearchService storeSearchService) {
        this.storeSearchService = storeSearchService;
    }

    /**
     * 按城市与关键词搜索营业门店及匹配菜品。
     *
     * @param city 可选城市
     * @param keyword 可选关键词
     * @return 门店搜索结果
     */
    @GetMapping
    public ApiResponse<List<StoreSearchView>> searchStores(
            @RequestParam(required = false) String city, @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(storeSearchService.search(city, keyword));
    }

    /**
     * 将服务参数校验异常转换为统一错误信封。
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
}
