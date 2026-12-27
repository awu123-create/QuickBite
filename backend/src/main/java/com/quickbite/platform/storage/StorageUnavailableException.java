package com.quickbite.platform.storage;

/**
 * MinIO 不可达或对象操作失败时抛出的基础设施异常。
 */
public final class StorageUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param message 面向服务端日志的可读错误消息
     * @param cause 原始 MinIO 或网络异常
     */
    public StorageUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
