/*
 * 测试数据：
 * - 商家会话角色为 MERCHANT 且授权门店 2；顾客会话角色为 CUSTOMER。
 * - 菜品上传文件为 PNG 字节，查询参数 purpose=MENU_ITEM、storeId=2；
 *   评价上传文件为 JPEG 字节，查询参数 purpose=REVIEW。
 * - StorageService 替身返回 quickbite-media 受控路径，读取替身返回固定 PNG 字节与 image/png。
 * - 未登录场景由 AuthService 抛出 401/40100；非法 purpose 使用 UNKNOWN。
 *
 * 期望结果：
 * - 两种用途共用 POST /api/files 并返回 201 与 code=0 的文件元信息。
 * - 菜品上传执行商家角色校验及门店授权校验；评价上传只要求顾客会话。
 * - 服务层抛出 multipart 大小异常时，统一 advice 返回 400/40000 与 5 MB 提示。
 * - 非法用途返回 400，未登录返回 401；文件读取返回 image/png 和一年公开缓存头。
 * - 共运行 6 个测试，期望 6 个通过。
 *
 * 测试过程：
 * 1. 使用 @WebMvcTest 加载 MediaController，并以 MockitoBean 替换 AuthService 与 StorageService。
 * 2. 用 MockMvc multipart 发送两种用途的上传请求并断言统一 JSON 信封。
 * 3. 验证错误映射，再通过 GET 路由断言下载响应头与二进制内容。
 */
package com.quickbite.modules.media.internal;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.platform.storage.StoredObject;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * 验证菜品图片与评价晒图共用的上传、读取和错误响应契约。
 */
@WebMvcTest(MediaController.class)
class MediaControllerTest {

    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01};
    private static final FileUploadView MENU_UPLOAD = new FileUploadView(
            "quickbite-media/items/2/dish.png", "/api/files/items/2/dish.png", "image/png", PNG.length);
    private static final FileUploadView REVIEW_UPLOAD = new FileUploadView(
            "quickbite-media/reviews/2026/12/review.jpg",
            "/api/files/reviews/2026/12/review.jpg",
            "image/jpeg",
            PNG.length);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private StorageService storageService;

    /** 菜品上传必须校验商家授权门店并返回受控路径。 */
    @Test
    void uploadsMenuImageAfterMerchantStoreAuthorization() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MockMultipartFile file = new MockMultipartFile("file", "dish.png", "image/png", PNG);
        when(authService.requireMerchantId(session)).thenReturn(9L);
        when(storageService.storeMenuImage(2L, file)).thenReturn(MENU_UPLOAD);

        mockMvc.perform(multipart("/api/files")
                        .file(file)
                        .param("purpose", "MENU_ITEM")
                        .param("storeId", "2")
                        .session(session))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.path").value("quickbite-media/items/2/dish.png"))
                .andExpect(jsonPath("$.data.url").value("/api/files/items/2/dish.png"))
                .andExpect(jsonPath("$.data.contentType").value("image/png"));

        verify(authService).requireMerchantStore(9L, 2L);
    }

    /** 评价晒图必须复用同一上传路由并只校验顾客会话。 */
    @Test
    void uploadsReviewImageThroughSharedRoute() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MockMultipartFile file = new MockMultipartFile("file", "review.jpg", "image/jpeg", PNG);
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(storageService.storeReviewImage(file)).thenReturn(REVIEW_UPLOAD);

        mockMvc.perform(multipart("/api/files")
                        .file(file)
                        .param("purpose", "REVIEW")
                        .session(session))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.path").value("quickbite-media/reviews/2026/12/review.jpg"))
                .andExpect(jsonPath("$.data.url").value("/api/files/reviews/2026/12/review.jpg"));

        verify(authService).requireCustomerId(session);
        verify(storageService).storeReviewImage(file);
    }

    /** 未支持的用途必须在鉴权和存储前返回 400。 */
    @Test
    void rejectsUnsupportedUploadPurpose() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "dish.png", "image/png", PNG);

        mockMvc.perform(multipart("/api/files").file(file).param("purpose", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.message").value("Unsupported media purpose."));

        verifyNoInteractions(authService, storageService);
    }

    /** 未登录上传必须返回 401 错误信封。 */
    @Test
    void mapsUnauthenticatedUploadTo401() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireMerchantId(session)).thenThrow(AuthException.unauthorized("Login is required."));
        MockMultipartFile file = new MockMultipartFile("file", "dish.png", "image/png", PNG);

        mockMvc.perform(multipart("/api/files")
                        .file(file)
                        .param("purpose", "MENU_ITEM")
                        .param("storeId", "2")
                        .session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));

        verifyNoInteractions(storageService);
    }

    /** 超过 5 MB 的 multipart 必须由统一 advice 映射为 400。 */
    @Test
    void mapsOversizedUploadTo400() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MockMultipartFile file = new MockMultipartFile("file", "dish.png", "image/png", PNG);
        when(authService.requireMerchantId(session)).thenReturn(9L);
        when(storageService.storeMenuImage(2L, file)).thenThrow(new MaxUploadSizeExceededException(5L * 1024 * 1024));

        mockMvc.perform(multipart("/api/files")
                        .file(file)
                        .param("purpose", "MENU_ITEM")
                        .param("storeId", "2")
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.message").value("Image must be at most 5 MB."));
    }

    /** 菜品图片读取必须返回 MinIO 元信息中的 MIME、字节与公开缓存头。 */
    @Test
    void readsControlledMenuImage() throws Exception {
        when(storageService.readMenuItemImage(2L, "dish.png")).thenReturn(new StoredObject(PNG, "image/png"));

        mockMvc.perform(get("/api/files/items/2/dish.png"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(PNG))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("max-age=31536000")))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("public")));
    }
}
