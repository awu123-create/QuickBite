package com.quickbite.modules.media;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 菜品图片与评价晒图共用的 MinIO 对象路径策略。
 *
 * <p>数据库只保存带桶名前缀的受控路径，例如
 * {@code quickbite-media/items/2/7c...jpg}；浏览器访问地址由同一路径派生。
 */
public final class MediaReferencePolicy {

    private static final Pattern SAFE_FILE_NAME = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_-]{0,100}\\.(jpg|png|webp)$");
    private static final Pattern REVIEW_YEAR = Pattern.compile("^\\d{4}$");
    private static final Pattern REVIEW_MONTH = Pattern.compile("^(0[1-9]|1[0-2])$");
    private static final int MAX_PATH_LENGTH = 255;

    private final String bucket;

    /**
     * @param bucket 媒体对象默认桶名，不能包含路径分隔符或空白
     */
    public MediaReferencePolicy(String bucket) {
        if (bucket == null
                || bucket.isBlank()
                || bucket.contains("/")
                || bucket.contains("\\")
                || bucket.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("bucket is invalid.");
        }
        this.bucket = bucket;
    }

    /**
     * @param storeId 门店 ID
     * @param fileName 由上传接口生成的安全文件名
     * @return 写入 {@code menu_item.image_url} 的受控路径
     */
    public String menuItemPath(long storeId, String fileName) {
        return itemPrefix(storeId) + requireSafeFileName(fileName);
    }

    /**
     * @param storeId 门店 ID
     * @param fileName 已上传文件名
     * @return 顾客端和商家端可直接访问的图片 URL
     */
    public String menuItemUrl(long storeId, String fileName) {
        return "/api/files/items/" + storeId + "/" + requireSafeFileName(fileName);
    }

    /**
     * @param storeId 门店 ID
     * @param fileName 已上传文件名
     * @return 默认桶内的对象键
     */
    public String menuItemObjectKey(long storeId, String fileName) {
        return "items/" + storeId + "/" + requireSafeFileName(fileName);
    }

    /**
     * @param storeId 门店 ID
     * @param path 待校验的菜单图片路径
     * @return 属于当前门店受控前缀时返回文件名
     */
    public Optional<String> menuItemFileName(long storeId, String path) {
        if (storeId <= 0 || path == null || path.length() > MAX_PATH_LENGTH || !path.startsWith(itemPrefix(storeId))) {
            return Optional.empty();
        }
        String fileName = path.substring(itemPrefix(storeId).length());
        return SAFE_FILE_NAME.matcher(fileName).matches() ? Optional.of(fileName) : Optional.empty();
    }

    /**
     * @param year 评价图片归档的四位年份
     * @param month 评价图片归档的两位月份，01 至 12
     * @param fileName 由上传接口生成的安全文件名
     * @return 写入 {@code review_image.image_url} 的受控路径
     */
    public String reviewImagePath(String year, String month, String fileName) {
        return reviewPrefix() + requireReviewDirectory(year, month) + "/" + requireSafeFileName(fileName);
    }

    /**
     * @param year 评价图片归档的四位年份
     * @param month 评价图片归档的两位月份
     * @param fileName 已上传文件名
     * @return 顾客端可直接访问的评价图片 URL
     */
    public String reviewImageUrl(String year, String month, String fileName) {
        return "/api/files/reviews/" + requireReviewDirectory(year, month) + "/" + requireSafeFileName(fileName);
    }

    /**
     * @param year 评价图片归档的四位年份
     * @param month 评价图片归档的两位月份
     * @param fileName 已上传文件名
     * @return 默认桶内的对象键
     */
    public String reviewImageObjectKey(String year, String month, String fileName) {
        return "reviews/" + requireReviewDirectory(year, month) + "/" + requireSafeFileName(fileName);
    }

    /**
     * @param path 待校验的评价图片路径
     * @return 属于受控评价前缀时返回文件名
     */
    public Optional<String> reviewImageFileName(String path) {
        if (path == null || path.length() > MAX_PATH_LENGTH || !path.startsWith(reviewPrefix())) {
            return Optional.empty();
        }
        String relativePath = path.substring(reviewPrefix().length());
        String[] segments = relativePath.split("/", -1);
        if (segments.length == 3 && isReviewDirectory(segments[0], segments[1]) && isSafeFileName(segments[2])) {
            return Optional.of(relativePath);
        }
        return Optional.empty();
    }

    /**
     * @param fileName 待校验文件名
     * @return 文件名是否为受控目录内允许的 JPEG、PNG 或 WebP 文件名
     */
    public boolean isSafeFileName(String fileName) {
        return fileName != null && SAFE_FILE_NAME.matcher(fileName).matches();
    }

    /**
     * @param year 四位年份
     * @param month 两位月份
     * @param fileName 安全文件名
     * @return 是否位于允许的评价图片目录
     */
    public boolean isSafeReviewLocation(String year, String month, String fileName) {
        return isReviewDirectory(year, month) && isSafeFileName(fileName);
    }

    private String itemPrefix(long storeId) {
        if (storeId <= 0) {
            throw new IllegalArgumentException("storeId must be positive.");
        }
        return bucket + "/items/" + storeId + "/";
    }

    private String reviewPrefix() {
        return bucket + "/reviews/";
    }

    private static String requireReviewDirectory(String year, String month) {
        if (!isReviewDirectory(year, month)) {
            throw new IllegalArgumentException("review directory is invalid.");
        }
        return year + "/" + month;
    }

    private static boolean isReviewDirectory(String year, String month) {
        return year != null
                && REVIEW_YEAR.matcher(year).matches()
                && month != null
                && REVIEW_MONTH.matcher(month).matches();
    }

    private static String requireSafeFileName(String fileName) {
        if (fileName == null || !SAFE_FILE_NAME.matcher(fileName).matches()) {
            throw new IllegalArgumentException("fileName is invalid.");
        }
        return fileName;
    }
}
