/*
 * 测试数据：
 * - 菜品图片上传使用门店 2，JPEG 内容以 FF D8 FF 开头，PNG 内容以 89 50 4E 47 0D 0A 1A 0A 开头，
 *   WebP 内容前 4 字节为 RIFF 且第 8 至 11 字节为 WEBP。
 * - 评价晒图上传使用同一组有效文件；非法输入包括空文件、SVG 文本、GIF 签名、
 *   伪造 image/png 的普通文本，以及 5 MB + 1 字节的 JPEG。
 * - ObjectStorage 替身为 Mockito 端口，仅验证对象键、内容与 MIME，不访问真实 MinIO。
 *
 * 期望结果：
 * - 三种合法图片分别生成 JPEG、PNG、WebP 扩展名和 MIME，写入 items/2 或 reviews 对象键，
 *   返回 quickbite-media 受控路径与对应 /api/files URL。
 * - 所有非法文件在对象存储调用前返回 400/40000；MinIO 异常映射为 500/50000。
 * - 非法门店 ID 或路径穿越文件名读取时返回 404/40400，不访问对象存储。
 * - 共运行 6 个测试，期望 6 个通过。
 *
 * 测试过程：
 * 1. 使用真实 MediaReferencePolicy("quickbite-media") 与 Mock ObjectStorage 构造 StorageService。
 * 2. 调用上传方法并用 ArgumentCaptor 核对 ObjectStorage.put 的对象键、字节和 MIME。
 * 3. 调用非法上传与读取，断言异常状态、错误码和不发生对象存储交互。
 */
package com.quickbite.modules.media.internal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.modules.media.MediaReferencePolicy;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.storage.ObjectStorage;
import com.quickbite.platform.storage.StorageUnavailableException;
import com.quickbite.platform.storage.StoredObject;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

/**
 * 验证媒体上传的签名识别、大小限制、受控路径与错误映射。
 */
@ExtendWith(MockitoExtension.class)
class StorageServiceTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x01};
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F', 0x00, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 0x00};

    @Mock
    private ObjectStorage objectStorage;

    private StorageService storageService;

    /** 初始化使用真实路径策略和替身对象存储的媒体服务。 */
    @BeforeEach
    void setUp() {
        storageService = new StorageService(objectStorage, new MediaReferencePolicy("quickbite-media"));
    }

    /** 合法 JPEG、PNG、WebP 必须按实际签名生成扩展名、MIME、对象键与访问 URL。 */
    @Test
    void storesValidatedMenuAndReviewImages() {
        FileUploadView jpeg =
                storageService.storeMenuImage(2L, new MockMultipartFile("file", "ignored.svg", "image/svg+xml", JPEG));
        FileUploadView png =
                storageService.storeMenuImage(2L, new MockMultipartFile("file", "dish.txt", "text/plain", PNG));
        FileUploadView webp =
                storageService.storeReviewImage(new MockMultipartFile("file", "review.gif", "image/gif", WEBP));

        assertEquals("image/jpeg", jpeg.contentType());
        assertEquals(JPEG.length, jpeg.size());
        assertTrue(jpeg.path().matches("quickbite-media/items/2/[0-9a-f-]{36}\\.jpg"));
        assertEquals(jpeg.url(), "/api/files/items/2/" + fileName(jpeg.path()));
        assertEquals("image/png", png.contentType());
        assertTrue(png.path().endsWith(".png"));
        assertEquals("image/webp", webp.contentType());
        assertTrue(webp.path().matches("quickbite-media/reviews/\\d{4}/(0[1-9]|1[0-2])/[0-9a-f-]{36}\\.webp"));
        assertEquals(webp.url(), "/api/files/reviews/" + webp.path().substring("quickbite-media/reviews/".length()));

        ArgumentCaptor<String> objectKeys = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<byte[]> contents = ArgumentCaptor.forClass(byte[].class);
        verify(objectStorage).put(objectKeys.capture(), contents.capture(), eq("image/jpeg"));
        verify(objectStorage).put(any(String.class), any(byte[].class), eq("image/png"));
        verify(objectStorage).put(any(String.class), any(byte[].class), eq("image/webp"));
        assertTrue(objectKeys.getAllValues().getFirst().matches("items/2/[0-9a-f-]{36}\\.jpg"));
        assertArrayEquals(JPEG, contents.getAllValues().getFirst());
    }

    /** SVG、GIF、伪造 MIME 与空文件必须在写对象前返回 400。 */
    @Test
    void rejectsUnsupportedAndEmptyImagesBeforeStorage() {
        assertBadRequest(new MockMultipartFile(
                "file", "image.svg", "image/png", "<svg></svg>".getBytes(StandardCharsets.UTF_8)));
        assertBadRequest(
                new MockMultipartFile("file", "image.gif", "image/gif", new byte[] {'G', 'I', 'F', '8', '9', 'a', 0}));
        assertBadRequest(
                new MockMultipartFile("file", "fake.png", "image/png", "plain text".getBytes(StandardCharsets.UTF_8)));
        assertBadRequest(new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]));

        verifyNoInteractions(objectStorage);
    }

    /** 超过 5 MB 的图片必须在写对象前返回 400。 */
    @Test
    void rejectsImageOverFiveMegabytes() {
        byte[] oversized = new byte[StorageService.MAX_IMAGE_BYTES + 1];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;

        assertBadRequest(new MockMultipartFile("file", "large.jpg", "image/jpeg", oversized));

        verifyNoInteractions(objectStorage);
    }

    /** 读取必须拒绝穿越文件名或非法门店 ID，并返回 404。 */
    @Test
    void rejectsUnsafeImageReads() {
        ApiException traversal =
                assertThrows(ApiException.class, () -> storageService.readMenuItemImage(2L, "../item.jpg"));
        ApiException invalidStore =
                assertThrows(ApiException.class, () -> storageService.readMenuItemImage(0L, "uuid.jpg"));

        assertEquals(HttpStatus.NOT_FOUND, traversal.status());
        assertEquals(40400, traversal.code());
        assertEquals(HttpStatus.NOT_FOUND, invalidStore.status());
        verifyNoInteractions(objectStorage);
    }

    /** MinIO 写入异常必须映射为不泄漏内部细节的 500。 */
    @Test
    void mapsStorageFailureTo500() {
        doThrow(new StorageUnavailableException("MinIO offline", new IllegalStateException("connection refused")))
                .when(objectStorage)
                .put(any(String.class), any(byte[].class), any(String.class));

        ApiException exception = assertBadRequest(
                new MockMultipartFile("file", "dish.jpg", "image/jpeg", JPEG), HttpStatus.INTERNAL_SERVER_ERROR);

        assertEquals(50000, exception.code());
        assertEquals("Image storage is unavailable.", exception.getMessage());
    }

    /** 合法读取必须返回对象存储中的二进制副本和 MIME。 */
    @Test
    void readsControlledImageByObjectKey() {
        when(objectStorage.get("items/2/uuid.jpg")).thenReturn(Optional.of(new StoredObject(JPEG, "image/jpeg")));

        StoredObject image = storageService.readMenuItemImage(2L, "uuid.jpg");

        assertEquals("image/jpeg", image.contentType());
        assertArrayEquals(JPEG, image.content());
    }

    private void assertBadRequest(MockMultipartFile file) {
        assertBadRequest(file, HttpStatus.BAD_REQUEST);
    }

    private ApiException assertBadRequest(MockMultipartFile file, HttpStatus expectedStatus) {
        ApiException exception = assertThrows(ApiException.class, () -> storageService.storeMenuImage(2L, file));
        assertEquals(expectedStatus, exception.status());
        return exception;
    }

    private static String fileName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
