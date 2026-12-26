// @vitest-environment node

import { describe, expect, it } from 'vitest'
import { createApiProxy } from '../../vite.config'
import { closeProxiedStreamOnUpstreamAbort } from '../../vite.config'

class FakeUpstreamResponse {
  private readonly listeners = new Map<string, Array<() => void>>()

  on(event: 'error' | 'aborted', listener: () => void): void {
    const list = this.listeners.get(event) ?? []
    list.push(listener)
    this.listeners.set(event, list)
  }

  emit(event: 'error' | 'aborted'): void {
    for (const listener of this.listeners.get(event) ?? []) listener()
  }
}

class FakeProxy {
  private readonly listeners: Array<
    (proxyRes: FakeUpstreamResponse, req: unknown, res: FakeDownstream) => void
  > = []

  on(
    _event: 'proxyRes',
    listener: (proxyRes: FakeUpstreamResponse, req: unknown, res: FakeDownstream) => void,
  ): void {
    this.listeners.push(listener)
  }

  emitProxyRes(proxyRes: FakeUpstreamResponse, res: FakeDownstream): void {
    for (const listener of this.listeners) listener(proxyRes, {}, res)
  }
}

class FakeDownstream {
  destroyCount = 0

  get destroyed(): boolean {
    return this.destroyCount > 0
  }

  destroy(): void {
    this.destroyCount += 1
  }
}

describe('Vite API proxy upstream abort handling', () => {
  it('wires the abort hook into the /api proxy without changing timeout settings', () => {
    const options = createApiProxy('http://localhost:18080')['/api']

    expect(options?.target).toBe('http://localhost:18080')
    expect(options?.changeOrigin).toBe(true)
    expect(options?.timeout).toBe(30 * 60 * 1000)
    expect(options?.proxyTimeout).toBe(30 * 60 * 1000)
    expect(options?.configure).toBeTypeOf('function')
  })

  it('destroys downstream only once when upstream emits error or abort', () => {
    const proxy = new FakeProxy()
    const upstream = new FakeUpstreamResponse()
    const downstream = new FakeDownstream()

    closeProxiedStreamOnUpstreamAbort(proxy)
    proxy.emitProxyRes(upstream, downstream)

    expect(downstream.destroyed).toBe(false)
    upstream.emit('error')
    expect(downstream.destroyCount).toBe(1)

    upstream.emit('aborted')
    expect(downstream.destroyCount).toBe(1)
  })

  it('also closes downstream on upstream aborted without error event', () => {
    const proxy = new FakeProxy()
    const upstream = new FakeUpstreamResponse()
    const downstream = new FakeDownstream()

    closeProxiedStreamOnUpstreamAbort(proxy)
    proxy.emitProxyRes(upstream, downstream)
    upstream.emit('aborted')

    expect(downstream.destroyCount).toBe(1)
  })
})
