package com.quickbite.platform.storage;

/**
 * 从对象存储读取出的单个受控媒体对象。
 */
public final class StoredObject {

    private final byte[] content;
    private final String contentType;

    /**
     * @param content 图片文件二进制内容
     * @param contentType 上传时检测并保存的图片 MIME 类型
     */
    public StoredObject(byte[] content, String contentType) {
        if (content == null) {
            throw new IllegalArgumentException("content must not be null.");
        }
        if (contentType == null || contentType.isBlank()) {
            throw new IllegalArgumentException("contentType must not be blank.");
        }
        this.content = content.clone();
        this.contentType = contentType;
    }

    /**
     * @return 图片二进制内容的副本
     */
    public byte[] content() {
        return content.clone();
    }

    /**
     * @return 图片 MIME 类型，例如 {@code image/jpeg}
     */
    public String contentType() {
        return contentType;
    }

    /**
     * @return 图片字节数
     */
    public int size() {
        return content.length;
    }
}
