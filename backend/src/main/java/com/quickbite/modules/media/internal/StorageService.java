package com.quickbite.modules.media.internal;

import com.quickbite.modules.media.MediaReferencePolicy;
import com.quickbite.platform.storage.ObjectStorage;
import com.quickbite.platform.storage.StorageUnavailableException;
import com.quickbite.platform.storage.StoredObject;
import java.io.IOException;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 媒体文件签名校验、受控路径生成与 MinIO 读写服务。
 */
@Service
class StorageService {

    static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    private final ObjectStorage objectStorage;
    private final MediaReferencePolicy referencePolicy;

    /**
     * @param objectStorage 平台对象存储端口
     * @param referencePolicy 受控媒体路径策略
     */
    StorageService(ObjectStorage objectStorage, MediaReferencePolicy referencePolicy) {
        this.objectStorage = objectStorage;
        this.referencePolicy = referencePolicy;
    }

    /**
     * 校验并保存当前门店的菜品图片。
     *
     * @param storeId 已授权门店 ID
     * @param file 上传的图片文件
     * @return 受控路径、访问 URL、实际 MIME 类型与大小
     */
    FileUploadView storeMenuImage(long storeId, MultipartFile file) {
        return storeImage(
                file,
                fileName -> new UploadLocation(
                        referencePolicy.menuItemObjectKey(storeId, fileName),
                        referencePolicy.menuItemPath(storeId, fileName),
                        referencePolicy.menuItemUrl(storeId, fileName)));
    }

    /**
     * 校验并保存评价晒图。
     *
     * @param file 上传的图片文件
     * @return 受控路径、访问 URL、实际 MIME 类型与大小
     */
    FileUploadView storeReviewImage(MultipartFile file) {
        YearMonth archiveMonth = YearMonth.now(ZoneId.of("Asia/Shanghai"));
        String year = "%04d".formatted(archiveMonth.getYear());
        String month = "%02d".formatted(archiveMonth.getMonthValue());
        return storeImage(
                file,
                fileName -> new UploadLocation(
                        referencePolicy.reviewImageObjectKey(year, month, fileName),
                        referencePolicy.reviewImagePath(year, month, fileName),
                        referencePolicy.reviewImageUrl(year, month, fileName)));
    }

    /**
     * 读取当前门店前缀下的菜品图片。
     *
     * @param storeId 门店 ID
     * @param fileName 安全文件名
     * @return 图片二进制与 MIME 类型
     */
    StoredObject readMenuItemImage(long storeId, String fileName) {
        if (storeId <= 0 || !referencePolicy.isSafeFileName(fileName)) {
            throw MediaException.notFound("Image not found.");
        }
        return getObject(referencePolicy.menuItemObjectKey(storeId, fileName));
    }

    /**
     * 读取评价前缀下的晒图。
     *
     * @param year 评价图片归档的四位年份
     * @param month 评价图片归档的两位月份
     * @param fileName 安全文件名
     * @return 图片二进制与 MIME 类型
     */
    StoredObject readReviewImage(String year, String month, String fileName) {
        if (!referencePolicy.isSafeReviewLocation(year, month, fileName)) {
            throw MediaException.notFound("Image not found.");
        }
        return getObject(referencePolicy.reviewImageObjectKey(year, month, fileName));
    }

    private static ValidatedImage validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw MediaException.badRequest("Image file is required.");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw MediaException.badRequest("Image must be at most 5 MB.");
        }
        byte[] content = readContent(file);
        if (content.length > MAX_IMAGE_BYTES) {
            throw MediaException.badRequest("Image must be at most 5 MB.");
        }
        return new ValidatedImage(content, detectImageFormat(content));
    }

    private static byte[] readContent(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw MediaException.badRequest("Image file could not be read.");
        }
    }

    private FileUploadView storeImage(MultipartFile file, Function<String, UploadLocation> locationFactory) {
        ValidatedImage validated = validateImage(file);
        ImageFormat format = validated.format();
        byte[] content = validated.content();
        UploadLocation location = locationFactory.apply(UUID.randomUUID() + "." + format.extension());
        putObject(location.objectKey(), content, format.contentType());
        return new FileUploadView(location.path(), location.url(), format.contentType(), content.length);
    }

    private static ImageFormat detectImageFormat(byte[] content) {
        if (startsWith(content, 0xFF, 0xD8, 0xFF)) {
            return ImageFormat.JPEG;
        }
        if (startsWith(content, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return ImageFormat.PNG;
        }
        if (content.length >= 12
                && startsWith(content, 0x52, 0x49, 0x46, 0x46)
                && content[8] == 0x57
                && content[9] == 0x45
                && content[10] == 0x42
                && content[11] == 0x50) {
            return ImageFormat.WEBP;
        }
        throw MediaException.badRequest("Only JPEG, PNG, and WebP images are allowed.");
    }

    private static boolean startsWith(byte[] content, int... signature) {
        if (content.length < signature.length) {
            return false;
        }
        for (int index = 0; index < signature.length; index++) {
            if ((content[index] & 0xFF) != signature[index]) {
                return false;
            }
        }
        return true;
    }

    private void putObject(String objectKey, byte[] content, String contentType) {
        try {
            objectStorage.put(objectKey, content, contentType);
        } catch (StorageUnavailableException exception) {
            throw MediaException.storageUnavailable("Image storage is unavailable.");
        }
    }

    private StoredObject getObject(String objectKey) {
        try {
            Optional<StoredObject> stored = objectStorage.get(objectKey);
            return stored.orElseThrow(() -> MediaException.notFound("Image not found."));
        } catch (StorageUnavailableException exception) {
            throw MediaException.storageUnavailable("Image storage is unavailable.");
        }
    }

    private enum ImageFormat {
        /** JPEG 文件，使用 {@code .jpg} 扩展名。 */
        JPEG("jpg", "image/jpeg"),
        /** PNG 文件，使用 {@code .png} 扩展名。 */
        PNG("png", "image/png"),
        /** WebP 文件，使用 {@code .webp} 扩展名。 */
        WEBP("webp", "image/webp");

        private final String extension;
        private final String contentType;

        ImageFormat(String extension, String contentType) {
            this.extension = extension;
            this.contentType = contentType;
        }

        String extension() {
            return extension;
        }

        String contentType() {
            return contentType;
        }
    }

    private static final class ValidatedImage {

        private final byte[] content;
        private final ImageFormat format;

        private ValidatedImage(byte[] content, ImageFormat format) {
            this.content = content.clone();
            this.format = format;
        }

        private byte[] content() {
            return content.clone();
        }

        private ImageFormat format() {
            return format;
        }
    }

    private record UploadLocation(String objectKey, String path, String url) {}
}
