import { afterEach, describe, expect, it, vi } from 'vitest'
import { createSnapshotSse } from './snapshot-sse'
import type {
  SnapshotRefreshContext,
  SnapshotSseController,
  SnapshotSseOptions,
  SseSourceLike,
} from './types'

interface Deferred {
  promise: Promise<void>
  resolve: () => void
  reject: (reason: unknown) => void
}

interface SnapshotCall extends Deferred {
  context: SnapshotRefreshContext
}

function createDeferred(): Deferred {
  let resolvePromise: () => void = () => undefined
  let rejectPromise: (reason: unknown) => void = () => undefined
  const promise = new Promise<void>((resolve, reject) => {
    resolvePromise = () => resolve()
    rejectPromise = (reason: unknown) => reject(reason)
  })
  return { promise, resolve: resolvePromise, reject: rejectPromise }
}

class FakeSource implements SseSourceLike {
  readonly listeners = new Map<string, Set<(event: MessageEvent) => void>>()
  onerror: ((event: Event) => void) | null = null
  readyState = 0
  closed = false
  readonly url: string

  constructor(url: string) {
    this.url = url
  }

  addEventListener(type: string, listener: (event: MessageEvent) => void): void {
    const listeners = this.listeners.get(type) ?? new Set<(event: MessageEvent) => void>()
    listeners.add(listener)
    this.listeners.set(type, listeners)
  }

  removeEventListener(type: string, listener: (event: MessageEvent) => void): void {
    this.listeners.get(type)?.delete(listener)
  }

  close(): void {
    this.closed = true
    this.readyState = 2
  }

  emit(type: string): void {
    const event = new MessageEvent(type, { data: '{}' })
    for (const listener of [...(this.listeners.get(type) ?? [])]) listener(event)
  }

  fail(readyState: number): void {
    this.readyState = readyState
    this.onerror?.(new Event('error'))
  }

  listenerCount(type: string): number {
    return this.listeners.get(type)?.size ?? 0
  }
}

interface Harness {
  controller: SnapshotSseController
  snapshot: ReturnType<typeof vi.fn>
  calls: SnapshotCall[]
  sources: FakeSource[]
  eventSourceFactory: ReturnType<typeof vi.fn>
}

const controllers: SnapshotSseController[] = []

function createHarness(
  options: Partial<Pick<SnapshotSseOptions, 'events' | 'debounceMs'>> = {},
): Harness {
  const calls: SnapshotCall[] = []
  const sources: FakeSource[] = []
  const snapshot = vi.fn((context: SnapshotRefreshContext): Promise<void> => {
    const deferred = createDeferred()
    calls.push({ ...deferred, context })
    return deferred.promise
  })
  const eventSourceFactory = vi.fn((url: string): SseSourceLike => {
    const source = new FakeSource(url)
    sources.push(source)
    return source
  })
  const controller = createSnapshotSse({
    url: '/events',
    events: ['order-status'],
    snapshot,
    eventSourceFactory,
    ...options,
  })
  controllers.push(controller)
  return { controller, snapshot, calls, sources, eventSourceFactory }
}

function getCall(harness: Harness, index: number): SnapshotCall {
  const call = harness.calls[index]
  if (!call) throw new Error(`Expected snapshot call ${index}, received ${harness.calls.length}`)
  return call
}

function getSource(harness: Harness, index: number): FakeSource {
  const source = harness.sources[index]
  if (!source) throw new Error(`Expected source ${index}, received ${harness.sources.length}`)
  return source
}

async function flushMicrotasks(): Promise<void> {
  for (let index = 0; index < 6; index += 1) await Promise.resolve()
}

async function resolveSnapshot(harness: Harness, index: number): Promise<void> {
  getCall(harness, index).resolve()
  await flushMicrotasks()
}

async function rejectSnapshot(harness: Harness, index: number, error: Error): Promise<void> {
  getCall(harness, index).reject(error)
  await flushMicrotasks()
}

async function startReady(harness: Harness): Promise<FakeSource> {
  const starting = harness.controller.start()
  await resolveSnapshot(harness, 0)
  const source = getSource(harness, 0)
  source.emit('connected')
  await vi.advanceTimersByTimeAsync(0)
  await resolveSnapshot(harness, 1)
  await starting
  return source
}

afterEach(() => {
  for (const controller of controllers) controller.stop()
  controllers.length = 0
  vi.useRealTimers()
})

describe('createSnapshotSse', () => {
  it('creates SSE only after S1 and resolves start after clean compensation', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    let settled = false
    const starting = harness.controller.start().then(() => {
      settled = true
    })

    expect(harness.snapshot).toHaveBeenCalledTimes(1)
    expect(getCall(harness, 0).context.reason).toBe('initial')
    expect(harness.eventSourceFactory).not.toHaveBeenCalled()
    expect(harness.controller.ready.value).toBe(false)
    expect(harness.controller.connection.value).toBe('connecting')

    await resolveSnapshot(harness, 0)
    expect(harness.eventSourceFactory).toHaveBeenCalledTimes(1)
    expect(getSource(harness, 0).url).toBe('/events')
    expect(harness.controller.ready.value).toBe(false)
    expect(settled).toBe(false)

    getSource(harness, 0).emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    expect(getCall(harness, 1).context.reason).toBe('connect')
    expect(harness.controller.ready.value).toBe(false)
    expect(harness.controller.connection.value).toBe('connecting')
    expect(settled).toBe(false)

    await resolveSnapshot(harness, 1)
    await starting
    expect(harness.controller.ready.value).toBe(true)
    expect(harness.controller.connection.value).toBe('open')
    expect(harness.controller.refreshing.value).toBe(false)
    expect(settled).toBe(true)
  })

  it('does not expose S1 as ready before the post-connected compensation succeeds', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const starting = harness.controller.start()

    await resolveSnapshot(harness, 0)
    expect(harness.controller.ready.value).toBe(false)

    getSource(harness, 0).emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    expect(harness.controller.ready.value).toBe(false)

    await resolveSnapshot(harness, 1)
    await starting
    expect(harness.controller.ready.value).toBe(true)
  })

  it('runs a trailing refresh for an event arriving during compensation', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const starting = harness.controller.start()
    await resolveSnapshot(harness, 0)
    getSource(harness, 0).emit('connected')
    await vi.advanceTimersByTimeAsync(0)

    getSource(harness, 0).emit('order-status')
    await resolveSnapshot(harness, 1)
    expect(harness.calls).toHaveLength(3)
    expect(getCall(harness, 2).context.reason).toBe('event')
    expect(harness.controller.ready.value).toBe(false)

    await resolveSnapshot(harness, 2)
    await starting
    expect(harness.controller.ready.value).toBe(true)
    expect(harness.controller.connection.value).toBe('open')
  })

  it('uses a fixed debounce window and coalesces events during a refresh', async () => {
    vi.useFakeTimers()
    const harness = createHarness({ debounceMs: 150 })
    const source = await startReady(harness)

    source.emit('order-status')
    source.emit('order-status')
    source.emit('order-status')
    await vi.advanceTimersByTimeAsync(149)
    expect(harness.calls).toHaveLength(2)
    await vi.advanceTimersByTimeAsync(1)
    expect(harness.calls).toHaveLength(3)

    source.emit('order-status')
    source.emit('order-status')
    await resolveSnapshot(harness, 2)
    expect(harness.calls).toHaveLength(4)

    await resolveSnapshot(harness, 3)
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(4)
  })

  it('ignores connected entries in the business event list', async () => {
    vi.useFakeTimers()
    const harness = createHarness({ events: ['connected', 'order-status', 'connected'] })
    const starting = harness.controller.start()
    await resolveSnapshot(harness, 0)
    const source = getSource(harness, 0)

    expect(source.listenerCount('connected')).toBe(1)
    source.emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    expect(harness.calls).toHaveLength(2)

    await resolveSnapshot(harness, 1)
    await starting
    expect(harness.calls).toHaveLength(2)
  })

  it('keeps ready through native reconnection and restores open after compensation', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const source = await startReady(harness)

    source.fail(0)
    expect(harness.controller.connection.value).toBe('reconnecting')
    expect(harness.controller.ready.value).toBe(true)
    expect(source.closed).toBe(false)

    source.emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    expect(getCall(harness, 2).context.reason).toBe('connect')
    expect(harness.controller.connection.value).toBe('reconnecting')
    expect(harness.controller.ready.value).toBe(true)

    await resolveSnapshot(harness, 2)
    expect(harness.controller.connection.value).toBe('open')
    expect(harness.controller.ready.value).toBe(true)
  })

  it('resolves start without becoming ready on a fatal close before ready', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const starting = harness.controller.start()
    await resolveSnapshot(harness, 0)

    getSource(harness, 0).fail(2)
    await starting
    expect(harness.controller.connection.value).toBe('closed')
    expect(harness.controller.ready.value).toBe(false)
    expect(harness.controller.refreshing.value).toBe(false)
  })

  it('settles start after compensation failure and recovers on a later refresh', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const error = new Error('compensation failed')
    const starting = harness.controller.start()
    await resolveSnapshot(harness, 0)
    getSource(harness, 0).emit('connected')
    await vi.advanceTimersByTimeAsync(0)

    await rejectSnapshot(harness, 1, error)
    await starting
    expect(harness.controller.ready.value).toBe(false)
    expect(harness.controller.lastError.value).toBe(error)
    expect(harness.controller.refreshing.value).toBe(false)

    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(0)
    await resolveSnapshot(harness, 2)
    expect(harness.controller.ready.value).toBe(true)
    expect(harness.controller.connection.value).toBe('open')
    expect(harness.controller.lastError.value).toBeNull()
  })

  it('reports initial snapshot failure without creating SSE and can restart', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const error = new Error('initial failed')
    const starting = harness.controller.start()
    await rejectSnapshot(harness, 0, error)
    await starting

    expect(harness.controller.lastError.value).toBe(error)
    expect(harness.controller.connection.value).toBe('closed')
    expect(harness.controller.ready.value).toBe(false)
    expect(harness.eventSourceFactory).not.toHaveBeenCalled()

    const restarting = harness.controller.restart('/next-events')
    await resolveSnapshot(harness, 1)
    expect(getSource(harness, 0).url).toBe('/next-events')
    getSource(harness, 0).emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    await resolveSnapshot(harness, 2)
    await restarting

    expect(harness.controller.lastError.value).toBeNull()
    expect(harness.controller.connection.value).toBe('open')
    expect(harness.controller.ready.value).toBe(true)
  })

  it('keeps ready after a background failure and clears lastError on manual refresh', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    await startReady(harness)
    const error = new Error('background failed')

    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(0)
    await rejectSnapshot(harness, 2, error)
    expect(harness.controller.ready.value).toBe(true)
    expect(harness.controller.lastError.value).toBe(error)
    expect(harness.controller.connection.value).toBe('open')
    expect(harness.controller.refreshing.value).toBe(false)

    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(0)
    await resolveSnapshot(harness, 3)
    expect(harness.controller.lastError.value).toBeNull()
    expect(harness.controller.ready.value).toBe(true)
    expect(harness.controller.connection.value).toBe('open')
  })

  it('settles a pending start when stop aborts the initial snapshot', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const starting = harness.controller.start()
    const pending = getCall(harness, 0)

    harness.controller.stop()
    await starting
    expect(pending.context.signal.aborted).toBe(true)
    expect(harness.controller.connection.value).toBe('idle')

    await resolveSnapshot(harness, 0)
    expect(harness.calls).toHaveLength(1)
    expect(harness.eventSourceFactory).not.toHaveBeenCalled()
    expect(harness.controller.ready.value).toBe(false)
  })

  it('aborts and cleans up on stop, ignoring a late snapshot settlement', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const starting = harness.controller.start()
    await resolveSnapshot(harness, 0)
    const source = getSource(harness, 0)
    source.emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    const pending = getCall(harness, 1)

    expect(pending.context.signal.aborted).toBe(false)
    expect(source.listenerCount('connected')).toBe(1)
    harness.controller.stop()
    await starting

    expect(pending.context.signal.aborted).toBe(true)
    expect(source.closed).toBe(true)
    expect(source.listenerCount('connected')).toBe(0)
    expect(source.listenerCount('order-status')).toBe(0)
    expect(source.onerror).toBeNull()
    expect(harness.controller.connection.value).toBe('idle')
    expect(harness.controller.ready.value).toBe(false)
    expect(harness.controller.refreshing.value).toBe(false)

    await resolveSnapshot(harness, 1)
    source.emit('order-status')
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(2)
    expect(harness.controller.connection.value).toBe('idle')
  })

  it('closes the old source on restart and ignores its later events', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const oldSource = await startReady(harness)

    const restarting = harness.controller.restart('/new-events')
    expect(oldSource.closed).toBe(true)
    oldSource.emit('order-status')
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(3)
    expect(getCall(harness, 2).context.reason).toBe('initial')

    await resolveSnapshot(harness, 2)
    const newSource = getSource(harness, 1)
    expect(newSource.url).toBe('/new-events')
    newSource.emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    await resolveSnapshot(harness, 3)
    await restarting

    oldSource.emit('order-status')
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(4)
    expect(harness.controller.connection.value).toBe('open')
  })

  it('ignores refresh outside an active run and merges repeated manual refreshes', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(0)

    await startReady(harness)
    harness.controller.refresh()
    harness.controller.refresh()
    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(0)
    expect(harness.calls).toHaveLength(3)
    await resolveSnapshot(harness, 2)
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(3)

    harness.controller.stop()
    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(3)
  })

  it('clears refreshing after S1 while waiting for the connected handshake', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    void harness.controller.start()

    await resolveSnapshot(harness, 0)
    expect(harness.eventSourceFactory).toHaveBeenCalledTimes(1)
    expect(harness.controller.refreshing.value).toBe(false)
    expect(harness.controller.ready.value).toBe(false)

    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(1)
  })

  it('keeps a fatal stream close terminal when compensation finishes later', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const starting = harness.controller.start()
    await resolveSnapshot(harness, 0)
    const source = getSource(harness, 0)
    source.emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    expect(harness.calls).toHaveLength(2)

    source.fail(2)
    await starting
    expect(harness.controller.connection.value).toBe('closed')
    expect(harness.controller.ready.value).toBe(false)

    await resolveSnapshot(harness, 1)
    expect(harness.controller.connection.value).toBe('closed')
    expect(harness.controller.ready.value).toBe(false)
    expect(harness.controller.refreshing.value).toBe(false)
  })

  it('cancels a pending debounced refresh when the stream closes permanently', async () => {
    vi.useFakeTimers()
    const harness = createHarness({ debounceMs: 100 })
    const source = await startReady(harness)

    source.emit('order-status')
    source.fail(2)
    await vi.advanceTimersByTimeAsync(1000)

    expect(harness.controller.connection.value).toBe('closed')
    expect(harness.calls).toHaveLength(2)
  })

  it('waits for a later connected compensation when initial S2 outlives a disconnect', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    let settled = false
    const starting = harness.controller.start().then(() => {
      settled = true
    })
    await resolveSnapshot(harness, 0)
    const source = getSource(harness, 0)
    source.emit('connected')
    await vi.advanceTimersByTimeAsync(0)

    source.fail(0)
    await resolveSnapshot(harness, 1)
    expect(harness.controller.connection.value).toBe('reconnecting')
    expect(harness.controller.ready.value).toBe(false)
    expect(settled).toBe(false)

    source.emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    expect(getCall(harness, 2).context.reason).toBe('connect')
    await resolveSnapshot(harness, 2)
    await starting
    expect(harness.controller.ready.value).toBe(true)
    expect(harness.controller.connection.value).toBe('open')
    expect(settled).toBe(true)
  })

  it('keeps reconnecting after ready reconnection compensation fails until refresh succeeds', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const source = await startReady(harness)
    const error = new Error('reconnection compensation failed')

    source.fail(0)
    source.emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    await rejectSnapshot(harness, 2, error)
    expect(harness.controller.connection.value).toBe('reconnecting')
    expect(harness.controller.ready.value).toBe(true)
    expect(harness.controller.lastError.value).toBe(error)

    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(0)
    await resolveSnapshot(harness, 3)
    expect(harness.controller.connection.value).toBe('open')
    expect(harness.controller.lastError.value).toBeNull()
  })

  it.each(['resolve', 'reject'] as const)(
    'keeps reconnecting when an in-flight event refresh settles with $outcome',
    async (outcome) => {
      vi.useFakeTimers()
      const harness = createHarness({ debounceMs: 100 })
      const source = await startReady(harness)
      const error = new Error(`event ${outcome}`)
      source.emit('order-status')
      await vi.advanceTimersByTimeAsync(100)
      expect(harness.calls).toHaveLength(3)

      source.fail(0)
      if (outcome === 'resolve') {
        await resolveSnapshot(harness, 2)
      } else {
        await rejectSnapshot(harness, 2, error)
      }

      expect(harness.controller.connection.value).toBe('reconnecting')
      expect(harness.controller.ready.value).toBe(true)
      expect(harness.controller.lastError.value).toBe(outcome === 'reject' ? error : null)
    },
  )

  it('preserves a connected trailing refresh when the in-flight snapshot rejects', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const source = await startReady(harness)
    const error = new Error('stale refresh failed')

    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(0)
    source.fail(0)
    source.emit('connected')
    await rejectSnapshot(harness, 2, error)

    expect(harness.calls).toHaveLength(4)
    expect(getCall(harness, 3).context.reason).toBe('connect')
    expect(harness.controller.lastError.value).toBe(error)

    await resolveSnapshot(harness, 3)
    expect(harness.controller.lastError.value).toBeNull()
    expect(harness.controller.connection.value).toBe('open')
  })

  it('ignores manual refresh while S1 is pending', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const starting = harness.controller.start()

    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(1)
    expect(getCall(harness, 0).context.reason).toBe('initial')

    await resolveSnapshot(harness, 0)
    const source = getSource(harness, 0)
    source.emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    await resolveSnapshot(harness, 1)
    await starting
    expect(harness.controller.ready.value).toBe(true)
    expect(harness.controller.connection.value).toBe('open')
  })

  it('ignores refresh after initial snapshot failure and preserves its error', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const error = new Error('initial failed permanently')
    const starting = harness.controller.start()
    await rejectSnapshot(harness, 0, error)
    await starting

    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(1)
    expect(harness.controller.lastError.value).toBe(error)
    expect(harness.controller.connection.value).toBe('closed')
  })

  it('ignores refresh after the event source factory fails', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const error = new Error('source factory failed')
    harness.eventSourceFactory.mockImplementation((): SseSourceLike => {
      throw error
    })
    const starting = harness.controller.start()
    await resolveSnapshot(harness, 0)
    await starting

    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(1)
    expect(harness.controller.lastError.value).toBe(error)
    expect(harness.controller.connection.value).toBe('closed')
  })

  it('promotes manual refresh ahead of a pending event debounce timer', async () => {
    vi.useFakeTimers()
    const harness = createHarness({ debounceMs: 100 })
    const source = await startReady(harness)

    source.emit('order-status')
    await vi.advanceTimersByTimeAsync(40)
    expect(harness.calls).toHaveLength(2)
    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(0)
    expect(harness.calls).toHaveLength(3)
    expect(getCall(harness, 2).context.reason).toBe('manual')

    await resolveSnapshot(harness, 2)
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(3)
  })

  it('promotes connected ahead of debounce and preserves its reason against later events', async () => {
    vi.useFakeTimers()
    const harness = createHarness({ debounceMs: 100 })
    const source = await startReady(harness)

    source.emit('order-status')
    source.fail(0)
    await vi.advanceTimersByTimeAsync(40)
    source.emit('connected')
    source.emit('order-status')
    await vi.advanceTimersByTimeAsync(0)

    expect(harness.calls).toHaveLength(3)
    expect(getCall(harness, 2).context.reason).toBe('connect')
    await resolveSnapshot(harness, 2)
    await vi.advanceTimersByTimeAsync(1000)
    expect(harness.calls).toHaveLength(3)
    expect(harness.controller.connection.value).toBe('open')
  })

  it('does not let an old run settlement alter a new run state', async () => {
    vi.useFakeTimers()
    const harness = createHarness()
    const oldSource = await startReady(harness)

    harness.controller.refresh()
    await vi.advanceTimersByTimeAsync(0)
    expect(harness.calls).toHaveLength(3)

    const restarting = harness.controller.restart('/new-events')
    await resolveSnapshot(harness, 3)
    const newSource = getSource(harness, 1)
    newSource.emit('connected')
    await vi.advanceTimersByTimeAsync(0)
    expect(harness.calls).toHaveLength(5)
    expect(harness.controller.refreshing.value).toBe(true)
    expect(harness.controller.connection.value).toBe('connecting')

    await resolveSnapshot(harness, 2)
    expect(harness.controller.refreshing.value).toBe(true)
    expect(harness.controller.connection.value).toBe('connecting')
    expect(harness.controller.ready.value).toBe(false)
    expect(oldSource.closed).toBe(true)

    await resolveSnapshot(harness, 4)
    await restarting
    expect(harness.controller.refreshing.value).toBe(false)
    expect(harness.controller.connection.value).toBe('open')
    expect(harness.controller.ready.value).toBe(true)
  })
})
