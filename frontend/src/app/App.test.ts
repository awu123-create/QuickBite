import App from '@/app/App.vue'
import { createAppQueryClient } from '@/app/query-client'
import { createAppRouter } from '@/app/router'
import { setLocale } from '@/shared/i18n'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory } from 'vue-router'

afterEach(() => {
  vi.unstubAllGlobals()
  setLocale('en')
  localStorage.clear()
})

describe('application shell and routing', () => {
  it('switches the rendered health check from English to Chinese', async () => {
    localStorage.clear()
    setLocale('en')
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({
        ok: true,
        status: 200,
        json: async () => ({ code: 0, data: { status: 'UP', database: 'UP' } }),
      })),
    )

    const router = createAppRouter(createMemoryHistory())
    await router.push('/')
    await router.isReady()

    const wrapper = mount(App, {
      global: {
        plugins: [router, [VueQueryPlugin, { queryClient: createAppQueryClient() }]],
      },
    })
    await flushPromises()

    expect(wrapper.text()).toContain('API and database reachable')
    expect(wrapper.get('a').attributes('href')).toBe('#main-content')

    const englishButton = wrapper.findAll('button').find((button) => button.text() === 'EN')
    const chineseButton = wrapper.findAll('button').find((button) => button.text() === '中文')

    expect(englishButton).toBeDefined()
    expect(chineseButton).toBeDefined()
    expect(englishButton?.attributes('aria-pressed')).toBe('true')
    expect(chineseButton?.attributes('aria-pressed')).toBe('false')

    await chineseButton?.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('API 与数据库连接正常')
    expect(wrapper.text()).toContain('MySQL 8.4')
    expect(englishButton?.attributes('aria-pressed')).toBe('false')
    expect(chineseButton?.attributes('aria-pressed')).toBe('true')
    expect(document.documentElement.lang).toBe('zh-CN')
  })

  it('redirects an unknown path to the shell home route', async () => {
    const router = createAppRouter(createMemoryHistory())

    await router.push('/nonexistent')
    await router.isReady()

    expect(router.currentRoute.value.path).toBe('/')
    expect(router.currentRoute.value.name).toBe('home')
  })
})
