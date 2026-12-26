import { readonly, ref } from 'vue'
import { defaultEventSourceFactory } from './types'
import type {
  SnapshotRefreshReason,
  SnapshotSseFactory,
  SseConnectionStatus,
  SseSourceLike,
} from './types'

const refreshReasonPriority: Record<SnapshotRefreshReason, number> = {
  initial: 4,
  connect: 3,
  manual: 2,
  event: 1,
}

interface RunState {
  readonly generation: number
  readonly controller: AbortController
  readonly settleStart: () => void
  readonly startPromise: Promise<void>
  source: SseSourceLike | null
  timer: ReturnType<typeof setTimeout> | null
  dirty: boolean
  running: boolean
  reason: SnapshotRefreshReason
  active: boolean
  handshakePending: boolean
  streamDisconnected: boolean
  settledInitial: boolean
  connectedListener: ((event: MessageEvent) => void) | null
  eventListeners: Array<{
    type: string
    listener: (event: MessageEvent) => void
  }>
}

export const createSnapshotSse: SnapshotSseFactory = (options) => {
  const connection = ref<SseConnectionStatus>('idle')
  const ready = ref(false)
  const refreshing = ref(false)
  const lastError = ref<unknown | null>(null)

  let currentRun: RunState | null = null
  let generation = 0
  let url = options.url

  const isCurrent = (run: RunState): boolean =>
    run.active && currentRun === run && run.generation === generation

  const settleStart = (run: RunState): void => {
    if (run.settledInitial) return
    run.settledInitial = true
    run.settleStart()
  }

  const cleanup = (): void => {
    generation += 1
    const run = currentRun
    if (!run) return

    currentRun = null
    run.active = false
    run.dirty = false
    run.running = false

    if (run.timer !== null) {
      clearTimeout(run.timer)
      run.timer = null
    }

    run.controller.abort()

    const source = run.source
    if (source) {
      if (run.connectedListener) {
        source.removeEventListener('connected', run.connectedListener)
      }
      for (const { type, listener } of run.eventListeners) {
        source.removeEventListener(type, listener)
      }
      source.onerror = null
      source.close()
    }

    settleStart(run)
  }

  const runLoop = async (run: RunState): Promise<void> => {
    if (!isCurrent(run) || run.running) return

    run.running = true
    refreshing.value = true
    let failed = false

    while (run.dirty && isCurrent(run)) {
      failed = false
      run.dirty = false
      const reason = run.reason

      try {
        await options.snapshot({ signal: run.controller.signal, reason })
      } catch (error) {
        if (!isCurrent(run) || run.controller.signal.aborted) return
        lastError.value = error
        if (!run.dirty || run.source?.readyState === 2) {
          failed = true
          break
        }
        continue
      }

      if (!isCurrent(run) || run.controller.signal.aborted) return
      lastError.value = null
    }

    if (!isCurrent(run)) return

    run.running = false
    refreshing.value = false

    const streamClosed = run.source?.readyState === 2
    if (streamClosed) {
      run.handshakePending = false
      connection.value = 'closed'
      settleStart(run)
      return
    }

    if (run.streamDisconnected) {
      connection.value = 'reconnecting'
      return
    }

    if (run.handshakePending) {
      if (failed) {
        connection.value = ready.value ? 'reconnecting' : 'connecting'
        settleStart(run)
      } else if (!run.dirty) {
        run.handshakePending = false
        ready.value = true
        connection.value = 'open'
        settleStart(run)
      }
      return
    }

    if (ready.value) connection.value = 'open'
  }

  const scheduleRefresh = (run: RunState, reason: SnapshotRefreshReason, delay: number): void => {
    if (!isCurrent(run)) return

    const wasDirty = run.dirty
    run.dirty = true
    if (!wasDirty || refreshReasonPriority[reason] > refreshReasonPriority[run.reason]) {
      run.reason = reason
    }
    if (run.running) return

    if (run.timer !== null) {
      if (delay > 0) return
      clearTimeout(run.timer)
      run.timer = null
    }

    run.timer = setTimeout(() => {
      if (!isCurrent(run)) return
      run.timer = null
      void runLoop(run)
    }, delay)
  }

  const handleConnected = (run: RunState): void => {
    if (!isCurrent(run)) return

    run.handshakePending = true
    run.streamDisconnected = false
    connection.value = ready.value ? 'reconnecting' : 'connecting'
    scheduleRefresh(run, 'connect', 0)
  }

  const handleSourceError = (run: RunState, source: SseSourceLike): void => {
    if (!isCurrent(run)) return

    run.streamDisconnected = true
    if (source.readyState === 2) {
      run.dirty = false
      if (run.timer !== null) {
        clearTimeout(run.timer)
        run.timer = null
      }
      connection.value = 'closed'
      if (!run.running) refreshing.value = false
      if (!ready.value) settleStart(run)
      return
    }

    connection.value = 'reconnecting'
  }

  const start = (): Promise<void> => {
    cleanup()

    let resolveStart: () => void = () => undefined
    const startPromise = new Promise<void>((resolve) => {
      resolveStart = () => resolve()
    })
    const run: RunState = {
      generation,
      controller: new AbortController(),
      settleStart: resolveStart,
      startPromise,
      source: null,
      timer: null,
      dirty: false,
      running: false,
      reason: 'initial',
      active: true,
      handshakePending: false,
      streamDisconnected: true,
      settledInitial: false,
      connectedListener: null,
      eventListeners: [],
    }
    currentRun = run

    ready.value = false
    connection.value = 'connecting'
    lastError.value = null
    refreshing.value = true

    const bootstrap = async (): Promise<void> => {
      try {
        await options.snapshot({ signal: run.controller.signal, reason: 'initial' })
      } catch (error) {
        if (!isCurrent(run) || run.controller.signal.aborted) return
        lastError.value = error
        connection.value = 'closed'
        refreshing.value = false
        run.active = false
        if (currentRun === run) currentRun = null
        settleStart(run)
        return
      }

      if (!isCurrent(run)) return

      refreshing.value = false

      let source: SseSourceLike
      try {
        source = (options.eventSourceFactory ?? defaultEventSourceFactory)(url)
      } catch (error) {
        if (!isCurrent(run)) return
        lastError.value = error
        connection.value = 'closed'
        refreshing.value = false
        run.active = false
        if (currentRun === run) currentRun = null
        settleStart(run)
        return
      }

      run.source = source
      run.connectedListener = () => handleConnected(run)
      source.addEventListener('connected', run.connectedListener)

      const eventTypes = new Set(options.events ?? [])
      eventTypes.delete('connected')
      for (const type of eventTypes) {
        const listener = () => scheduleRefresh(run, 'event', options.debounceMs ?? 150)
        run.eventListeners.push({ type, listener })
        source.addEventListener(type, listener)
      }

      source.onerror = () => handleSourceError(run, source)
    }

    void bootstrap()
    return startPromise
  }

  return {
    connection: readonly(connection),
    ready: readonly(ready),
    refreshing: readonly(refreshing),
    lastError: readonly(lastError),
    start,
    restart: (nextUrl: string): Promise<void> => {
      url = nextUrl
      return start()
    },
    stop: (): void => {
      cleanup()
      connection.value = 'idle'
      ready.value = false
      refreshing.value = false
      lastError.value = null
    },
    refresh: (): void => {
      const run = currentRun
      if (run?.source) scheduleRefresh(run, 'manual', 0)
    },
  }
}
