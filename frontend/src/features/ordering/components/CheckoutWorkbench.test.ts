/*
 * 测试数据：
 * - 门店 1 结算预览含 Herb Chicken Rice 32.00×2 与 Jasmine Iced Tea 12.00×1，总额 76.00。
 * - 当前顾客已有默认地址 1；POST /api/orders 返回订单 2000（PENDING_PAYMENT，总额 76.00）。
 *
 * 期望结果：
 * - 页面通过 /api/orders/checkout-preview 自动加载购物车、地址并预选默认地址。
 * - 提交锁单发送 `{storeId:1,addressId:1,remark:"No cilantro"}`，发出 created [2000]。
 * - 共运行 1 个测试，期望 1 个通过。
 *
 * 测试过程：
 * 1. 使用 mock fetch 模拟结算预览和锁单响应，挂载 CheckoutWorkbench。
 * 2. 等待默认地址与订单摘要渲染，填写订单备注。
 * 3. 点击锁单按钮，断言 POST 请求体与 created 事件。
 */
import type { CheckoutPreview, CustomerOrderDetail } from '@/shared/api/generated/models'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CheckoutWorkbench from './CheckoutWorkbench.vue'

const preview: CheckoutPreview = {
  storeId: 1,
  storeName: 'QuickBite Central Kitchen',
  storeOpen: true,
  storeCity: 'Shanghai',
  storeAddress: '18 People Road, Huangpu',
  openingHours: '10:00-22:00',
  items: [
    {
      itemId: 1,
      categoryId: 7,
      name: 'Herb Chicken Rice',
      description: null,
      price: 32,
      imageUrl: null,
      quantity: 2,
      lineTotal: 64,
      isAvailable: true,
    },
    {
      itemId: 3,
      categoryId: 2,
      name: 'Jasmine Iced Tea',
      description: null,
      price: 12,
      imageUrl: null,
      quantity: 1,
      lineTotal: 12,
      isAvailable: true,
    },
  ],
  totalQuantity: 3,
  totalAmount: 76,
  hasUnavailableItems: false,
  addresses: [
    {
      addressId: 1,
      label: 'Home',
      recipientName: 'Alex Morgan',
      recipientPhone: '13800001001',
      city: 'Shanghai',
      addressLine: '88 West Nanjing Road, Apt 602',
      isDefault: true,
      createdAt: '2026-12-26T04:00:00Z',
      updatedAt: '2026-12-26T04:00:00Z',
    },
  ],
  defaultAddressId: 1,
}

const created: CustomerOrderDetail = {
  orderId: 2000,
  storeId: 1,
  storeName: 'QuickBite Central Kitchen',
  status: 'PENDING_PAYMENT',
  contactName: 'Alex Morgan',
  contactPhone: '13800001001',
  deliveryAddress: '88 West Nanjing Road, Apt 602, Shanghai',
  remark: 'No cilantro',
  totalAmount: 76,
  paymentMethod: null,
  paidAt: null,
  createdAt: '2026-12-27T05:00:00Z',
  updatedAt: '2026-12-27T05:00:00Z',
  items: [],
}

function jsonResponse(body: unknown, status = 200): Response {
  return { ok: status >= 200 && status < 300, status, json: async () => body } as Response
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('CheckoutWorkbench', () => {
  it('locks the store cart with the selected address and emits the new order', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url === '/api/orders' && init?.method === 'POST') {
        return jsonResponse({ code: 0, message: 'ok', data: created }, 201)
      }
      if (url === '/api/orders/checkout-preview?storeId=1') {
        return jsonResponse({ code: 0, message: 'ok', data: preview })
      }
      return jsonResponse({ code: 0, message: 'ok', data: preview })
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(CheckoutWorkbench, {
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

    await vi.waitFor(() => {
      expect(wrapper.text()).toContain('Alex Morgan')
      expect(wrapper.text()).toContain('76.00')
    })
    await wrapper.get('textarea[name="checkout-order-note"]').setValue('No cilantro')
    const submitButton = wrapper
      .findAll('button')
      .find((button) => button.text().trim() === 'Lock order and continue to payment')
    if (!submitButton) throw new Error('Lock order button was not found')
    await submitButton.trigger('click')
    await flushPromises()

    const orderCall = fetchMock.mock.calls.find(
      ([url, init]) => String(url) === '/api/orders' && init?.method === 'POST',
    )
    expect(JSON.parse(String(orderCall?.[1]?.body))).toEqual({
      storeId: 1,
      addressId: 1,
      remark: 'No cilantro',
    })
    await vi.waitFor(() => expect(wrapper.emitted('created')).toEqual([[2000]]))
  })
})
