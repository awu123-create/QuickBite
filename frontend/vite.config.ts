import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv, type ProxyOptions } from 'vite'
import vue from '@vitejs/plugin-vue'
import tailwindcss from '@tailwindcss/vite'

const SSE_TIMEOUT_MS = 30 * 60 * 1000

function createApiProxy(apiTarget: string): Record<string, ProxyOptions> {
  return {
    '/api': {
      target: apiTarget,
      changeOrigin: true,
      // 与后端 SseHub 的 30 分钟连接上限保持一致，避免长连接被代理提前断开。
      timeout: SSE_TIMEOUT_MS,
      proxyTimeout: SSE_TIMEOUT_MS,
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
    },
    preview: {
      host: '0.0.0.0',
      port: 4173,
      proxy,
    },
  }
})
