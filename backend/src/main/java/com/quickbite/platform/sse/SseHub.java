package com.quickbite.platform.sse;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 进程内 SSE 频道管理器，负责连接注册、握手、心跳、广播与异常连接清理。
 *
 * <p>本组件是纯技术基础设施，不访问数据库，也不执行鉴权。
 */
@Component
public class SseHub {

    static final long RETRY_MILLISECONDS = 3000L;
    static final long HEARTBEAT_INTERVAL_MILLISECONDS = 15000L;
    private static final long CONNECTION_TIMEOUT_MILLISECONDS =
            Duration.ofMinutes(30).toMillis();
    private static final Logger LOGGER = LoggerFactory.getLogger(SseHub.class);

    private final Map<String, Set<SseEmitter>> subscribers = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeatScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "quickbite-sse-heartbeat");
        thread.setDaemon(true);
        return thread;
    });
    private ScheduledFuture<?> heartbeatTask;

    /**
     * 启动周期心跳任务。
     */
    @PostConstruct
    void startHeartbeat() {
        heartbeatTask = heartbeatScheduler.scheduleAtFixedRate(
                this::sendHeartbeats,
                HEARTBEAT_INTERVAL_MILLISECONDS,
                HEARTBEAT_INTERVAL_MILLISECONDS,
                TimeUnit.MILLISECONDS);
    }

    /**
     * 关闭当前实例的心跳线程。
     */
    @PreDestroy
    void shutdownHeartbeat() {
        if (heartbeatTask != null) {
            heartbeatTask.cancel(true);
        }
        heartbeatScheduler.shutdownNow();
    }

    /**
     * 为指定频道建立 SSE 连接并立即发送 {@code connected} 握手事件。
     *
     * @param channel 频道键
     * @return 已注册的 SSE emitter
     */
    public SseEmitter subscribe(String channel) {
        Objects.requireNonNull(channel, "channel");
        SseEmitter emitter = new SseEmitter(CONNECTION_TIMEOUT_MILLISECONDS);
        register(channel, emitter);
        return emitter;
    }

    /**
     * 向指定频道广播最小刷新信号。
     *
     * @param channel 频道键
     * @param eventName SSE 事件名
     * @param payload 事件负载
     */
    public void broadcast(String channel, String eventName, Object payload) {
        Set<SseEmitter> channelSubscribers = subscribers.get(channel);
        if (channelSubscribers == null || channelSubscribers.isEmpty()) {
            return;
        }
        SseEmitter.SseEventBuilder event = SseEmitter.event().name(eventName).data(payload);
        for (SseEmitter emitter : new ArrayList<>(channelSubscribers)) {
            send(channel, emitter, event);
        }
    }

    /**
     * @param storeId 门店 ID
     * @return 商家门店订单频道
     */
    public static String merchantStoreChannel(long storeId) {
        return "merchant:store:" + storeId;
    }

    /**
     * @param orderId 订单 ID
     * @return 顾客订单频道
     */
    public static String customerOrderChannel(long orderId) {
        return "customer:order:" + orderId;
    }

    /**
     * @return 骑手待抢配送池频道
     */
    public static String courierPoolChannel() {
        return "courier:pool";
    }

    void register(String channel, SseEmitter emitter) {
        subscribers
                .computeIfAbsent(channel, ignored -> ConcurrentHashMap.newKeySet())
                .add(emitter);
        emitter.onCompletion(() -> remove(channel, emitter));
        emitter.onTimeout(() -> {
            remove(channel, emitter);
            emitter.complete();
        });
        emitter.onError(error -> remove(channel, emitter));

        SseEmitter.SseEventBuilder connected = SseEmitter.event()
                .reconnectTime(RETRY_MILLISECONDS)
                .name("connected")
                .data(new ConnectedSignal(Instant.now()));
        send(channel, emitter, connected);
    }

    void sendHeartbeats() {
        for (Map.Entry<String, Set<SseEmitter>> entry : subscribers.entrySet()) {
            Set<SseEmitter> channelSubscribers = entry.getValue();
            for (SseEmitter emitter : new ArrayList<>(channelSubscribers)) {
                send(entry.getKey(), emitter, SseEmitter.event().comment("heartbeat"));
            }
        }
    }

    private void send(String channel, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException exception) {
            remove(channel, emitter);
            try {
                emitter.completeWithError(exception);
            } catch (IllegalStateException ignored) {
                LOGGER.debug("SSE connection was already closed while removing a failed subscriber.");
            }
        }
    }

    private void remove(String channel, SseEmitter emitter) {
        Set<SseEmitter> channelSubscribers = subscribers.get(channel);
        if (channelSubscribers == null) {
            return;
        }
        channelSubscribers.remove(emitter);
        if (channelSubscribers.isEmpty()) {
            subscribers.remove(channel, channelSubscribers);
        }
    }
}
