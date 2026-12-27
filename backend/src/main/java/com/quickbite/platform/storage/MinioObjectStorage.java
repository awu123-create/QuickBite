package com.quickbite.platform.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import io.minio.errors.ErrorResponseException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Optional;

/**
 * 使用 MinIO Java SDK 读写单一受控桶中的媒体对象。
 */
final class MinioObjectStorage implements ObjectStorage {

    private static final String NO_SUCH_KEY = "NoSuchKey";
    private static final String NO_SUCH_BUCKET = "NoSuchBucket";

    private final MinioClient minioClient;
    private final String bucket;
    private final Object bucketLock = new Object();
    private volatile boolean bucketReady;

    /**
     * @param minioClient MinIO 客户端
     * @param bucket 媒体对象默认桶
     */
    MinioObjectStorage(MinioClient minioClient, String bucket) {
        this.minioClient = minioClient;
        this.bucket = bucket;
    }

    /** {@inheritDoc} */
    @Override
    public void put(String objectKey, byte[] content, String contentType) {
        requireSafeObjectKey(objectKey);
        if (content == null) {
            throw new IllegalArgumentException("content must not be null.");
        }
        if (contentType == null || contentType.isBlank()) {
            throw new IllegalArgumentException("contentType must not be blank.");
        }
        ensureBucket();
        try (ByteArrayInputStream input = new ByteArrayInputStream(content)) {
            minioClient.putObject(
                    PutObjectArgs.builder().bucket(bucket).object(objectKey).contentType(contentType).stream(
                                    input, content.length, -1)
                            .build());
        } catch (IOException exception) {
            throw new StorageUnavailableException("Object storage stream could not be closed.", exception);
        } catch (Exception exception) {
            throw new StorageUnavailableException("Object storage write failed.", exception);
        }
    }

    /** {@inheritDoc} */
    @Override
    public Optional<StoredObject> get(String objectKey) {
        requireSafeObjectKey(objectKey);
        try {
            StatObjectResponse stat = minioClient.statObject(
                    StatObjectArgs.builder().bucket(bucket).object(objectKey).build());
            try (GetObjectResponse response = minioClient.getObject(
                    GetObjectArgs.builder().bucket(bucket).object(objectKey).build())) {
                byte[] content = response.readAllBytes();
                return Optional.of(new StoredObject(content, stat.contentType()));
            }
        } catch (ErrorResponseException exception) {
            if (NO_SUCH_KEY.equals(exception.errorResponse().code())
                    || NO_SUCH_BUCKET.equals(exception.errorResponse().code())) {
                return Optional.empty();
            }
            throw new StorageUnavailableException("Object storage read failed.", exception);
        } catch (Exception exception) {
            throw new StorageUnavailableException("Object storage read failed.", exception);
        }
    }

    private void ensureBucket() {
        if (bucketReady) {
            return;
        }
        synchronized (bucketLock) {
            if (bucketReady) {
                return;
            }
            try {
                if (!minioClient.bucketExists(
                        BucketExistsArgs.builder().bucket(bucket).build())) {
                    minioClient.makeBucket(
                            MakeBucketArgs.builder().bucket(bucket).build());
                }
                bucketReady = true;
            } catch (Exception exception) {
                throw new StorageUnavailableException("Object storage bucket is unavailable.", exception);
            }
        }
    }

    private static void requireSafeObjectKey(String objectKey) {
        if (objectKey == null
                || objectKey.isBlank()
                || objectKey.startsWith("/")
                || objectKey.contains("..")
                || objectKey.contains("\\")
                || objectKey.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("objectKey is outside the controlled storage scope.");
        }
    }
}
