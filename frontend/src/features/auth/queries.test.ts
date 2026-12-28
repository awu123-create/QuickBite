/*
 * 测试数据：
 * - QueryClient 中预置旧顾客的 auth/current 与 customer-orders 缓存。
 * - 登录响应为骑手 Drew Chen；退出接口返回成功。
 * - 活跃订阅场景初始显示 Old Customer，登录后应切换为 Drew Chen。
 *
 * 期望结果：
 * - 登录后只保留新骑手 auth/current，旧账号订单缓存被清除。
 * - 退出后全部业务缓存被清除，auth/current 写为 null。
 * - 活跃 auth 观察者收到新用户更新，不依赖刷新页面。
 * - 共运行 3 个测试，期望 3 个通过。
 *
 * 测试过程：
 * 1. 用 vi.fn fetch 替身返回骑手登录响应。
 * 2. 调用 signInWithPassword 和 signOutCurrentUser，检查 QueryClient 缓存。
 * 3. 挂载消费 useCurrentUserQuery 的最小组件，断言活动订阅立即显示新骑手。
 */
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import {
  authQueryKeys,
  signInWithPassword,
  signOutCurrentUser,
  useCurrentUserQuery,
} from './queries'

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('auth query cache isolation', () => {
  it('clears the previous account cache before storing a newly signed-in rider', async () => {
    const queryClient = new QueryClient()
    queryClient.setQueryData(authQueryKeys.current, {
      userId: 1,
      fullName: 'Old Customer',
      phone: '13800001001',
      role: 'CUSTOMER',
    })
    queryClient.setQueryData(['customer-orders'], [{ orderId: 1010 }])
    vi.stubGlobal(
      'fetch',
      vi.fn(async () =>
        jsonResponse({
          code: 0,
          message: 'ok',
          data: {
            userId: 3,
            email: 'courier@quickbite.test',
            fullName: 'Drew Chen',
            phone: '13800001003',
            role: 'COURIER',
          },
        }),
      ),
    )

    const user = await signInWithPassword(queryClient, {
      phone: '13800001003',
      password: 'demo1234',
      role: 'COURIER',
    })

    expect(user.role).toBe('COURIER')
    expect(queryClient.getQueryData(authQueryKeys.current)).toEqual(user)
    expect(queryClient.getQueryData(['customer-orders'])).toBeUndefined()
  })

  it('clears business caches when the current session signs out', async () => {
    const queryClient = new QueryClient()
    queryClient.setQueryData(authQueryKeys.current, { userId: 3, role: 'COURIER' })
    queryClient.setQueryData(['courier', 'profile'], { userId: 3 })
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => jsonResponse({ code: 0, message: 'ok', data: null })),
    )

    await signOutCurrentUser(queryClient)

    expect(queryClient.getQueryData(authQueryKeys.current)).toBeNull()
    expect(queryClient.getQueryData(['courier', 'profile'])).toBeUndefined()
  })

  it('updates an active auth observer when another role signs in', async () => {
    const queryClient = new QueryClient()
    queryClient.setQueryData(authQueryKeys.current, {
      userId: 1,
      fullName: 'Old Customer',
      phone: '13800001001',
      role: 'CUSTOMER',
    })
    vi.stubGlobal(
      'fetch',
      vi.fn(async () =>
        jsonResponse({
          code: 0,
          message: 'ok',
          data: {
            userId: 3,
            fullName: 'Drew Chen',
            phone: '13800001003',
            role: 'COURIER',
          },
        }),
      ),
    )
    const ActiveUser = defineComponent({
      setup() {
        const user = useCurrentUserQuery()
        return () => h('span', user.data.value?.fullName ?? 'none')
      },
    })
    const wrapper = mount(ActiveUser, {
      global: {
        plugins: [[VueQueryPlugin, { queryClient }]],
      },
    })
    expect(wrapper.text()).toBe('Old Customer')

    await signInWithPassword(queryClient, {
      phone: '13800001003',
      password: 'demo1234',
      role: 'COURIER',
    })
    await flushPromises()

    expect(wrapper.text()).toBe('Drew Chen')
  })
})
