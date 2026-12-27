package com.quickbite.platform.storage;

import java.util.Optional;

/**
 * 平台层对象存储端口，只处理受控桶内的对象键与二进制读写。
 */
public interface ObjectStorage {

    /**
     * 写入一个受控对象；必要时自动创建默认桶。
     *
     * @param objectKey 桶内对象键，例如 {@code items/1/uuid.jpg}
     * @param content 图片二进制内容
     * @param contentType 实际检测到的图片 MIME 类型
     */
    void put(String objectKey, byte[] content, String contentType);

    /**
     * 读取一个受控对象。
     *
     * @param objectKey 桶内对象键
     * @return 对象存在时返回二进制与 MIME 类型，否则返回空
     */
    Optional<StoredObject> get(String objectKey);
}
