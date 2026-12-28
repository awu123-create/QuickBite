import { fileURLToPath, URL } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import vue from '@vitejs/plugin-vue'
import { loadEnv, type ProxyOptions } from 'vite'
import { defineConfig } from 'vitest/config'

const SSE_TIMEOUT_MS = 30 * 60 * 1000

interface UpstreamResponseLike {
  on(event: 'error' | 'aborted', listener: () => void): unknown
}

interface DownstreamResponseLike {
  readonly destroyed: boolean
  destroy(): void
}

interface ProxyServerLike {
  on(
    event: 'proxyRes',
    listener: (proxyRes: UpstreamResponseLike, req: unknown, res: DownstreamResponseLike) => void,
  ): unknown
}

export function closeProxiedStreamOnUpstreamAbort(proxy: ProxyServerLike): void {
  proxy.on('proxyRes', (proxyRes, _req, res) => {
    const closeDownstream = (): void => {
      if (!res.destroyed) res.destroy()
    }

    proxyRes.on('error', closeDownstream)
    proxyRes.on('aborted', closeDownstream)
  })
}

export function createApiProxy(apiTarget: string): Record<string, ProxyOptions> {
  return {
    '/api': {
      target: apiTarget,
      changeOrigin: true,
      // 与后端 SseHub 的 30 分钟连接上限保持一致，避免长连接被代理提前断开。
      timeout: SSE_TIMEOUT_MS,
      proxyTimeout: SSE_TIMEOUT_MS,
      // SSE 响应头已发出后上游异常断开时，关闭下游流让浏览器立即重连。
      configure: (proxy) => {
        closeProxiedStreamOnUpstreamAbort(proxy)
      },
    },
  }
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'VITE_')
  const apiTarget = env.VITE_API_TARGET || 'http://localhost:8080'
  const proxy = createApiProxy(apiTarget)

  return {
    plugins: [vue(), tailwindcss()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      host: '0.0.0.0',
      port: 5173,
      proxy,
      watch: {
        ignored: ['**/android/**'],
      },
    },
    preview: {
      host: '0.0.0.0',
      port: 4173,
      proxy,
    },
    test: {
      environment: 'jsdom',
      globals: false,
      clearMocks: true,
      restoreMocks: true,
      setupFiles: ['./src/tests/setup.ts'],
      environmentOptions: {
        jsdom: {
          url: 'http://localhost:5173/',
        },
      },
    },
  }
})
