package com.quickbite.platform.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MinIO 对象存储连接与默认桶配置。
 *
 * @param endpoint MinIO S3 API 地址，例如 {@code http://localhost:9000}
 * @param accessKey MinIO 访问密钥，不能为空
 * @param secretKey MinIO 私密密钥，不能为空
 * @param bucket 菜品与评价图片共用的受控桶名，不能为空
 */
@ConfigurationProperties(prefix = "quickbite.storage")
public record StorageProperties(String endpoint, String accessKey, String secretKey, String bucket) {

    /**
     * 校验所有对象存储连接配置均为非空值。
     *
     * @param endpoint MinIO S3 API 地址
     * @param accessKey MinIO 访问密钥
     * @param secretKey MinIO 私密密钥
     * @param bucket 受控桶名
     */
    public StorageProperties {
        requireText(endpoint, "endpoint");
        requireText(accessKey, "accessKey");
        requireText(secretKey, "secretKey");
        requireText(bucket, "bucket");
    }

    private static void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("quickbite.storage." + fieldName + " must not be blank.");
        }
    }
}
