import App from '@/app/App.vue'
import { createAppQueryClient } from '@/app/query-client'
import { createAppRouter } from '@/app/router'
import type { AuthUser, CustomerOrderSummary } from '@/shared/api/generated/models'
import { setLocale } from '@/shared/i18n'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory } from 'vue-router'

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response
}

function unauthenticatedFetch(): ReturnType<typeof vi.fn> {
  return vi.fn(async (input: RequestInfo | URL) => {
    const url = String(input)
    if (url.endsWith('/api/auth/me')) {
      return jsonResponse({ code: 40101, message: 'Login is required.', data: null }, 401)
    }
    if (url.endsWith('/api/health')) {
      return jsonResponse({ code: 0, message: 'ok', data: { status: 'UP', database: 'UP' } })
    }
    return jsonResponse({ code: 0, message: 'ok', data: null })
  })
}

afterEach(() => {
  vi.unstubAllGlobals()
  setLocale('en')
  localStorage.clear()
})

describe('application shell and routing', () => {
  it('renders the operational home and switches the interface language', async () => {
    localStorage.clear()
    setLocale('en')
    vi.stubGlobal('fetch', unauthenticatedFetch())

    const router = createAppRouter(createMemoryHistory())
    await router.push('/')
    await router.isReady()

    const wrapper = mount(App, {
      global: {
        plugins: [router, [VueQueryPlugin, { queryClient: createAppQueryClient() }]],
      },
    })
    await flushPromises()

    expect(wrapper.text()).toContain('Choose a workspace')
    expect(wrapper.text()).toContain('Sign in to continue')
    expect(wrapper.get('a').attributes('href')).toBe('#main-content')

    const englishButton = wrapper.findAll('button').find((button) => button.text() === 'EN')
    const chineseButton = wrapper.findAll('button').find((button) => button.text() === '中文')

    expect(englishButton?.attributes('aria-pressed')).toBe('true')
    expect(chineseButton?.attributes('aria-pressed')).toBe('false')

    await chineseButton?.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('选择工作区')
    expect(wrapper.text()).toContain('登录后继续')
    expect(englishButton?.attributes('aria-pressed')).toBe('false')
    expect(chineseButton?.attributes('aria-pressed')).toBe('true')
    expect(document.documentElement.lang).toBe('zh-CN')
  })

  it('keeps the runtime health check on /health and localizes it', async () => {
    vi.stubGlobal('fetch', unauthenticatedFetch())

    const router = createAppRouter(createMemoryHistory())
    await router.push('/health')
    await router.isReady()

    const wrapper = mount(App, {
      global: {
        plugins: [router, [VueQueryPlugin, { queryClient: createAppQueryClient() }]],
      },
    })
    await flushPromises()

    expect(wrapper.text()).toContain('API and database reachable')
    expect(wrapper.text()).toContain('MySQL 8.4')
  })

  it('redirects an unknown path to the shell home route', async () => {
    const router = createAppRouter(createMemoryHistory())

    await router.push('/nonexistent')
    await router.isReady()

    expect(router.currentRoute.value.path).toBe('/')
    expect(router.currentRoute.value.name).toBe('home')
  })

  it('opens store search for the signed-in customer and keeps orders in navigation', async () => {
    const order: CustomerOrderSummary = {
      orderId: 1010,
      storeId: 1,
      storeName: 'QuickBite Central Kitchen',
      status: 'READY',
      totalAmount: 50,
      itemCount: 2,
      deliveryAddress: '88 West Nanjing Road, Apt 602, Shanghai',
      paidAt: '2026-12-27T04:58:00Z',
      createdAt: '2026-12-27T04:55:00Z',
      updatedAt: '2026-12-27T05:00:00Z',
    }
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input)
        if (url.endsWith('/api/auth/me')) {
          return jsonResponse({
            code: 0,
            message: 'ok',
            data: {
              userId: 1,
              email: null,
              fullName: 'Alex Morgan',
              phone: '13800001001',
              role: 'CUSTOMER',
            },
          })
        }
        if (url.endsWith('/api/orders')) {
          return jsonResponse({ code: 0, message: 'ok', data: [order] })
        }
        return jsonResponse({ code: 0, message: 'ok', data: null })
      }),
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

    expect(wrapper.text()).toContain('Find your next meal')
    expect(wrapper.find('input[type="number"]').exists()).toBe(false)
    expect(wrapper.find('input[name="store-search-city"]').exists()).toBe(true)

    const ordersLink = wrapper.get('a[href="/orders"]')
    await ordersLink.trigger('click')
    await flushPromises()

    await vi.waitFor(() => expect(router.currentRoute.value.path).toBe('/orders'))
    await vi.waitFor(() => {
      expect(wrapper.text()).toContain('#1010')
      expect(wrapper.text()).toContain('QuickBite Central Kitchen')
    })
  })

  it.each<[AuthUser, string]>([
    [
      {
        userId: 2,
        email: 'merchant@quickbite.test',
        fullName: 'Casey Lin',
        phone: '13800001002',
        role: 'MERCHANT',
      },
      'Merchant',
    ],
    [
      {
        userId: 3,
        email: 'courier@quickbite.test',
        fullName: 'Drew Chen',
        phone: '13800001003',
        role: 'COURIER',
      },
      'Courier',
    ],
  ])('renders the signed-in role badge for %s', async (user, roleLabel) => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        if (String(input).endsWith('/api/auth/me')) {
          return jsonResponse({ code: 0, message: 'ok', data: user })
        }
        return jsonResponse({ code: 0, message: 'ok', data: null })
      }),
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

    const account = wrapper.get('.qb-shell-user__copy')
    expect(account.text()).toContain(user.fullName)
    expect(account.text()).toContain(roleLabel)
  })

  it('shows order, menu and store workspaces to a signed-in merchant', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        if (String(input).endsWith('/api/auth/me')) {
          return jsonResponse({
            code: 0,
            message: 'ok',
            data: {
              userId: 2,
              email: 'merchant@quickbite.test',
              fullName: 'Casey Lin',
              phone: '13800001002',
              role: 'MERCHANT',
            },
          })
        }
        return jsonResponse({ code: 0, message: 'ok', data: null })
      }),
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

    expect(wrapper.get('a[href="/merchant/orders"]').text()).toContain('Merchant orders')
    expect(wrapper.get('a[href="/merchant/menu"]').text()).toContain('Merchant menu')
    expect(wrapper.get('a[href="/merchant/stores"]').text()).toContain('Merchant stores')
    expect(wrapper.get('a[href="/merchant/analytics"]').text()).toContain('Analytics')
  })
})
