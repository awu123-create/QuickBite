/*
 * 测试数据：
 * - 查询参数为 city=Shanghai、keyword=rice。
 * - /api/stores 返回门店 1 QuickBite Central Kitchen，营业中，匹配菜品 Herb Chicken Rice 32.00。
 *
 * 期望结果：
 * - 自动请求 `/api/stores?city=Shanghai&keyword=rice`。
 * - 展示门店、营业状态、地址时间与匹配菜品；点击 View menu 发出 open-store [1]。
 * - 共运行 1 个测试，期望 1 个通过。
 *
 * 测试过程：
 * 1. 使用 mock fetch 模拟门店搜索响应，挂载 StoreSearchPanel。
 * 2. 等待查询完成并渲染门店卡片与匹配菜品。
 * 3. 点击查看菜单按钮，断言请求地址与组件事件。
 */
import type { StoreSummary } from '@/shared/api/generated/models'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import StoreSearchPanel from './StoreSearchPanel.vue'

const store: StoreSummary = {
  storeId: 1,
  name: 'QuickBite Central Kitchen',
  cuisineType: 'Chinese',
  description: 'Signature meals prepared to order.',
  logoUrl: null,
  city: 'Shanghai',
  address: '18 People Road',
  phone: '021-55501001',
  openingHours: '10:00-22:00',
  isOpen: true,
  matchingItems: [{ itemId: 1, name: 'Herb Chicken Rice', price: 32, imageUrl: null }],
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('StoreSearchPanel', () => {
  it('loads matching stores and emits the selected store', async () => {
    const fetchMock = vi.fn(async (_input: RequestInfo | URL) => ({
      ok: true,
      status: 200,
      json: async () => ({ code: 0, message: 'ok', data: [store] }),
    }))
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(StoreSearchPanel, {
      props: { city: 'Shanghai', keyword: 'rice' },
      global: {
        plugins: [
          [
            VueQueryPlugin,
            {
              queryClient: new QueryClient({
                defaultOptions: { queries: { retry: false } },
              }),
            },
          ],
        ],
      },
    })

    await vi.waitFor(() => {
      expect(wrapper.text()).toContain('QuickBite Central Kitchen')
      expect(wrapper.text()).toContain('Herb Chicken Rice')
      expect(wrapper.text()).toContain('32.00')
    })
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/stores?city=Shanghai&keyword=rice')

    const menuButton = wrapper
      .findAll('button')
      .find((button) => button.text().trim() === 'View menu')
    if (!menuButton) throw new Error('View menu button was not found')
    await menuButton.trigger('click')

    expect(wrapper.emitted('open-store')).toEqual([[1]])
  })
})
