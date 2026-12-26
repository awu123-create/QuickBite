/*
 * 测试数据：
 * - 频道键固定为 merchant:store:2、order-status 事件负载使用订单 1012。
 * - 使用 Mockito 模拟正常、发送失败和带生命周期回调的 SseEmitter。
 * - 重连间隔固定 3000ms，心跳注释固定 heartbeat。
 *
 * 期望结果：
 * - 注册连接时立即发送 connected 握手，并携带 retry=3000。
 * - 广播会发送给正常连接；异常连接被移除，后续广播不再访问它。
 * - 心跳向当前频道发送 heartbeat 注释。
 * - completion、timeout、error 回调均会移除订阅者。
 *
 * 测试过程：
 * 1. 直接创建 SseHub，不启动 Spring 调度线程。
 * 2. 注册 Mockito emitter，逐步调用广播、心跳和回调。
 * 3. 通过发送事件参数和后续广播交互验证连接生命周期与隔离。
 */
package com.quickbite.platform.sse;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.quickbite.modules.order.OrderStatusSignal;
import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 验证进程内 SSE 频道注册、广播隔离、心跳和连接清理行为。
 */
class SseHubTest {

    private SseHub sseHub;

    /** 初始化不启动后台调度任务的 SseHub。 */
    @BeforeEach
    void setUp() {
        sseHub = new SseHub();
    }

    /** 关闭测试实例的调度器。 */
    @AfterEach
    void tearDown() {
        sseHub.shutdownHeartbeat();
    }

    /** 连接注册必须立即发送带重连间隔的 connected 握手。 */
    @Test
    void sendsConnectedHandshakeWhenRegistering() throws Exception {
        SseEmitter emitter = mock(SseEmitter.class);

        sseHub.register("merchant:store:2", emitter);

        ArgumentCaptor<SseEmitter.SseEventBuilder> eventCaptor =
                ArgumentCaptor.forClass(SseEmitter.SseEventBuilder.class);
        verify(emitter).send(eventCaptor.capture());
        String content = eventContent(eventCaptor.getValue());
        assertTrue(content.contains("retry:3000"), content);
        assertTrue(content.contains("connected"), content);
        assertTrue(content.contains("connectedAt"), content);
    }

    /** 单个坏连接发送失败后必须被移除，且不影响其他连接继续接收广播。 */
    @Test
    void isolatesFailedSubscriberDuringBroadcast() throws Exception {
        SseEmitter healthy = mock(SseEmitter.class);
        SseEmitter failed = mock(SseEmitter.class);
        sseHub.register("merchant:store:2", healthy);
        sseHub.register("merchant:store:2", failed);
        clearInvocations(healthy, failed);
        doThrow(new IOException("closed")).when(failed).send(any(SseEmitter.SseEventBuilder.class));
        OrderStatusSignal signal = new OrderStatusSignal(1012L, 2L, "PREPARING", Instant.parse("2026-12-26T03:00:00Z"));

        sseHub.broadcast("merchant:store:2", "order-status", signal);

        verify(healthy).send(any(SseEmitter.SseEventBuilder.class));
        verify(failed).send(any(SseEmitter.SseEventBuilder.class));
        verify(failed).completeWithError(any(IOException.class));

        clearInvocations(healthy, failed);
        sseHub.broadcast("merchant:store:2", "order-status", signal);
        verify(healthy).send(any(SseEmitter.SseEventBuilder.class));
        verify(failed, never()).send(any(SseEmitter.SseEventBuilder.class));
    }

    /** 心跳任务必须向当前订阅者发送 heartbeat 注释。 */
    @Test
    void sendsHeartbeatComment() throws Exception {
        SseEmitter emitter = mock(SseEmitter.class);
        sseHub.register("merchant:store:2", emitter);
        clearInvocations(emitter);

        sseHub.sendHeartbeats();

        ArgumentCaptor<SseEmitter.SseEventBuilder> eventCaptor =
                ArgumentCaptor.forClass(SseEmitter.SseEventBuilder.class);
        verify(emitter).send(eventCaptor.capture());
        assertTrue(eventContent(eventCaptor.getValue()).contains("heartbeat"));
    }

    /** completion、timeout 和 error 回调都必须移除对应订阅者。 */
    @Test
    void removesSubscribersThroughLifecycleCallbacks() throws Exception {
        AtomicReference<Runnable> completion = new AtomicReference<>();
        AtomicReference<Runnable> timeout = new AtomicReference<>();
        AtomicReference<Consumer<Throwable>> error = new AtomicReference<>();
        SseEmitter emitter = mock(SseEmitter.class);
        doAnswer(invocation -> {
                    completion.set(invocation.getArgument(0));
                    return null;
                })
                .when(emitter)
                .onCompletion(any(Runnable.class));
        doAnswer(invocation -> {
                    timeout.set(invocation.getArgument(0));
                    return null;
                })
                .when(emitter)
                .onTimeout(any(Runnable.class));
        doAnswer(invocation -> {
                    error.set(invocation.getArgument(0));
                    return null;
                })
                .when(emitter)
                .onError(any());
        sseHub.register("merchant:store:2", emitter);
        clearInvocations(emitter);

        completion.get().run();
        timeout.get().run();
        error.get().accept(new IOException("closed"));
        sseHub.broadcast("merchant:store:2", "order-status", new Object());

        verify(emitter, never()).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter).complete();
    }

    private static String eventContent(SseEmitter.SseEventBuilder builder) {
        StringBuilder content = new StringBuilder();
        for (ResponseBodyEmitter.DataWithMediaType item : builder.build()) {
            content.append(item.getData());
        }
        return content.toString();
    }
}
