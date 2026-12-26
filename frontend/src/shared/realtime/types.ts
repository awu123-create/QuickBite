import type { Ref } from 'vue'

export type SseConnectionStatus = 'idle' | 'connecting' | 'open' | 'reconnecting' | 'closed'

export type SnapshotRefreshReason = 'initial' | 'connect' | 'event' | 'manual'

export interface SnapshotRefreshContext {
  signal: AbortSignal
  reason: SnapshotRefreshReason
}

/**
 * 协调器需要的 EventSource 最小结构接口。原生 EventSource 与测试 FakeEventSource 都可传入。
 */
export interface SseSourceLike {
  readonly readyState: number
  onerror: ((event: Event) => void) | null
  close(): void
  addEventListener(type: string, listener: (event: MessageEvent) => void): void
  removeEventListener(type: string, listener: (event: MessageEvent) => void): void
}

export type EventSourceFactory = (url: string) => SseSourceLike

export const defaultEventSourceFactory: EventSourceFactory = (url) => new EventSource(url)

export interface SnapshotSseOptions {
  /** 初始 SSE 地址；restart 可切换到新地址。 */
  url: string
  /**
   * 强制拉取并写入外部缓存（例如 Vue Query）的回调。必须尊重 context.signal 或在完成后被忽略。
   * 协调器不保存业务数据副本。
   */
  snapshot: (context: SnapshotRefreshContext) => Promise<void>
  /** 需要触发防抖刷新的事件名，例如 ['order-status']；connected 由协调器内部处理，重复传入会被忽略。 */
  events?: readonly string[]
  /** 业务信号触发刷新的防抖时间，默认 150ms；connect 补偿与手动 refresh 不等待防抖。 */
  debounceMs?: number
  eventSourceFactory?: EventSourceFactory
}

export interface SnapshotSseController {
  readonly connection: Readonly<Ref<SseConnectionStatus>>
  /** 初次 connected 补偿快照（含期间追加的尾随刷新）全部成功后才为 true；重连期间保持 true。 */
  readonly ready: Readonly<Ref<boolean>>
  readonly refreshing: Readonly<Ref<boolean>>
  readonly lastError: Readonly<Ref<unknown | null>>

  /**
   * 清理已有实例状态并开始一轮：先拉 initial 快照，成功后建 SSE。
   * 收到 connected 后执行补偿快照，所有 dirty 尾随刷新干净完成后置 ready=true、connection='open'。
   * Promise 在初次补偿成功、初次快照失败、初次连接在 ready 前永久关闭，或被 stop/restart 终止时 resolve。
   */
  start(): Promise<void>
  /** 停止当前轮次并切换 URL 重新开始。 */
  restart(url: string): Promise<void>
  /** 关闭连接、取消请求、清理定时器并递增 generation，使旧回调失效；状态回到 idle。 */
  stop(): void
  /** 触发一次 manual 强制刷新；未处于活动轮次时忽略。 */
  refresh(): void
}

export type SnapshotSseFactory = (options: SnapshotSseOptions) => SnapshotSseController
