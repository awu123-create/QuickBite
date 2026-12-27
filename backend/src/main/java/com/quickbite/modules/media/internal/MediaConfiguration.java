package com.quickbite.modules.media.internal;

import com.quickbite.modules.media.MediaReferencePolicy;
import com.quickbite.platform.storage.StorageProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 媒体模块共享路径策略配置。
 */
@Configuration(proxyBeanMethods = false)
class MediaConfiguration {

    /**
     * @param properties MinIO 默认桶配置
     * @return 按当前桶名生成受控路径的策略
     */
    @Bean
    MediaReferencePolicy mediaReferencePolicy(StorageProperties properties) {
        return new MediaReferencePolicy(properties.bucket());
    }
}
