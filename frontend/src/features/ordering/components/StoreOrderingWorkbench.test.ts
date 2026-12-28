/*
 * 测试数据：
 * - 门店 1 营业中，分类 7 Rice Bowls 含可售 Herb Chicken Rice 32.00，受控图片路径
 *   quickbite-media/items/1/herb-chicken-rice.jpg。
 * - 初始门店购物车为空；PUT /api/cart/items/1 quantity=1 后返回该菜品 1 件、小计 32.00。
 * - 第二个测试初始购物车含 1 件 Herb Chicken Rice；DELETE /api/cart?storeId=1 返回空购物车。
 *
 * 期望结果：
 * - 页面加载菜单和本店购物车，菜品图片显示为 /api/files/items/1/herb-chicken-rice.jpg；
 *   加入菜品后显示数量与 32.00 小计。
 * - 请求体为 `{"quantity":1}`，结算按钮发出 checkout [1]。
 * - 点击 Clear cart 发出 DELETE 请求并显示空购物车状态。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 使用按 URL 与 HTTP 方法分流的 mock fetch，挂载 StoreOrderingWorkbench。
 * 2. 等待菜单与空购物车加载，点击 Herb Chicken Rice 的 Add。
 * 3. 等待购物车刷新，断言 PUT 请求并点击 Continue to checkout。
 * 4. 另挂载填充购物车场景，点击 Clear cart，等待空购物车文案并断言 DELETE 请求。
 */
import type { Cart, StoreMenu } from '@/shared/api/generated/models'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import StoreOrderingWorkbench from './StoreOrderingWorkbench.vue'

const menu: StoreMenu = {
  storeId: 1,
  name: 'QuickBite Central Kitchen',
  cuisineType: 'Chinese',
  description: 'Signature meals.',
  logoUrl: null,
  city: 'Shanghai',
  address: '18 People Road',
  phone: '021-55501001',
  openingHours: '10:00-22:00',
  isOpen: true,
  categories: [{ categoryId: 7, name: 'Rice Bowls', parentId: 1, sortOrder: 1 }],
  items: [
    {
      itemId: 1,
      categoryId: 7,
      name: 'Herb Chicken Rice',
      description: 'Roasted chicken and rice.',
      price: 32,
      imageUrl: 'quickbite-media/items/1/herb-chicken-rice.jpg',
      isAvailable: true,
    },
  ],
}

const emptyCart: Cart = {
  storeId: 1,
  storeName: 'QuickBite Central Kitchen',
  storeOpen: true,
  items: [],
  subtotal: 0,
  totalQuantity: 0,
}

const filledCart: Cart = {
  ...emptyCart,
  items: [
    {
      itemId: 1,
      categoryId: 7,
      name: 'Herb Chicken Rice',
      description: 'Roasted chicken and rice.',
      price: 32,
      imageUrl: null,
      quantity: 1,
      lineTotal: 32,
      isAvailable: true,
    },
  ],
  subtotal: 32,
  totalQuantity: 1,
}

function jsonResponse(body: unknown): Response {
  return { ok: true, status: 200, json: async () => body } as Response
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('StoreOrderingWorkbench', () => {
  it('adds a menu item to the store cart and continues to checkout', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url.endsWith('/menu')) return jsonResponse({ code: 0, message: 'ok', data: menu })
      if (url.endsWith('/api/cart/items/1') && init?.method === 'PUT') {
        return jsonResponse({ code: 0, message: 'ok', data: filledCart })
      }
      return jsonResponse({ code: 0, message: 'ok', data: emptyCart })
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(StoreOrderingWorkbench, {
      props: { storeId: 1 },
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

    await vi.waitFor(() => expect(wrapper.text()).toContain('Herb Chicken Rice'))
    expect(wrapper.get('.qb-menu-item__media img').attributes('src')).toBe(
      '/api/files/items/1/herb-chicken-rice.jpg',
    )
    const addButton = wrapper
      .get('[data-item-id="1"]')
      .findAll('button')
      .find((button) => button.text().trim() === 'Add')
    if (!addButton) throw new Error('Add button was not found')
    await addButton.trigger('click')
    await flushPromises()

    const putCall = fetchMock.mock.calls.find(
      ([url, init]) => String(url).endsWith('/api/cart/items/1') && init?.method === 'PUT',
    )
    expect(JSON.parse(String(putCall?.[1]?.body))).toEqual({ quantity: 1 })
    await vi.waitFor(() => expect(wrapper.text()).toContain('32.00'))

    const checkoutButton = wrapper
      .findAll('button')
      .find((button) => button.text().trim() === 'Continue to checkout')
    if (!checkoutButton) throw new Error('Checkout button was not found')
    expect(checkoutButton.attributes('disabled')).toBeUndefined()
    await checkoutButton.trigger('click')

    expect(wrapper.emitted('checkout')).toEqual([[1]])
  })

  it('clears the whole store cart with one request', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url.endsWith('/menu')) return jsonResponse({ code: 0, message: 'ok', data: menu })
      if (url === '/api/cart?storeId=1' && init?.method === 'DELETE') {
        return jsonResponse({ code: 0, message: 'ok', data: emptyCart })
      }
      if (url === '/api/cart?storeId=1') {
        return jsonResponse({ code: 0, message: 'ok', data: filledCart })
      }
      return jsonResponse({ code: 0, message: 'ok', data: emptyCart })
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(StoreOrderingWorkbench, {
      props: { storeId: 1 },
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

    await vi.waitFor(() => expect(wrapper.text()).toContain('Clear cart'))
    const clearButton = wrapper
      .findAll('button')
      .find((button) => button.text().trim() === 'Clear cart')
    if (!clearButton) throw new Error('Clear cart button was not found')
    await clearButton.trigger('click')

    await vi.waitFor(() => {
      expect(
        fetchMock.mock.calls.some(
          ([url, init]) => String(url) === '/api/cart?storeId=1' && init?.method === 'DELETE',
        ),
      ).toBe(true)
      expect(wrapper.text()).toContain('Cart is empty')
    })
    expect(wrapper.text()).not.toContain('Continue to checkout')
  })
})
