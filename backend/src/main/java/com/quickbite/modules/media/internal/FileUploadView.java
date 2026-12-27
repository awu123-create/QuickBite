package com.quickbite.modules.media.internal;

/**
 * 媒体上传成功后的文件元信息。
 *
 * @param path 写入 MySQL 图片字段的受控 MinIO 路径
 * @param url 浏览器可直接访问的同源图片地址
 * @param contentType 按文件签名检测出的图片 MIME 类型
 * @param size 图片字节数，最大 5 MB
 */
record FileUploadView(String path, String url, String contentType, long size) {}
