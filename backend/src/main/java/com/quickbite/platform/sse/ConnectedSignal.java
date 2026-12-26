package com.quickbite.platform.sse;

import java.time.Instant;

/**
 * SSE 连接建立成功后的握手指令。
 *
 * @param connectedAt 服务端完成连接注册的时间，UTC 时间点
 */
public record ConnectedSignal(Instant connectedAt) {}
