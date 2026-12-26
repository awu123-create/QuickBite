package com.quickbite.platform.session;

/**
 * 会话属性键常量，统一认证模块写入与其他模块读取的键名。
 */
public final class SessionKeys {

    /** 当前登录用户快照 {@link SessionUser} 的会话属性名。 */
    public static final String CURRENT_USER = "quickbite.session.currentUser";

    private SessionKeys() {}
}
