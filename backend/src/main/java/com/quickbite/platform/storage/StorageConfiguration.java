package com.quickbite.platform.storage;

import io.minio.MinioClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 注册 MinIO 客户端与平台对象存储适配器。
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StorageProperties.class)
class StorageConfiguration {

    /**
     * @param properties MinIO 连接配置
     * @return MinIO S3 协议客户端
     */
    @Bean
    MinioClient minioClient(StorageProperties properties) {
        return MinioClient.builder()
                .endpoint(properties.endpoint())
                .credentials(properties.accessKey(), properties.secretKey())
                .build();
    }

    /**
     * @param minioClient MinIO 客户端
     * @param properties 默认桶配置
     * @return 受控对象存储适配器
     */
    @Bean
    ObjectStorage objectStorage(MinioClient minioClient, StorageProperties properties) {
        return new MinioObjectStorage(minioClient, properties.bucket());
    }
}
