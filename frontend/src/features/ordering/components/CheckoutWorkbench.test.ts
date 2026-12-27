/*
 * 测试数据：
 * - 门店 1 购物车含 Herb Chicken Rice 32.00×2 与 Jasmine Iced Tea 12.00×1，小计 76.00。
 * - 当前顾客已有默认地址 1；POST /api/orders 返回订单 2000（PENDING_PAYMENT，总额 76.00）。
 * - 无地址场景新增 Family 地址 9，坐标为 31.2200/121.4800。
 *
 * 期望结果：
 * - 页面自动加载购物车和地址并预选默认地址。
 * - 提交锁单发送 `{storeId:1,addressId:1,remark:"No cilantro"}`，发出 created [2000]。
 * - 新地址表单提交完整文本与经纬度，成功后刷新地址列表并选中新地址。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 使用 mock fetch 模拟购物车、地址和锁单响应，挂载 CheckoutWorkbench。
 * 2. 等待默认地址与订单摘要渲染，填写订单备注。
 * 3. 点击锁单按钮，断言 POST 请求体与 created 事件。
 * 4. 在空地址列表场景填写地址和坐标，断言 POST /api/addresses 请求体与刷新结果。
 */
import type { Cart, CustomerAddress, CustomerOrderDetail } from '@/shared/api/generated/models'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CheckoutWorkbench from './CheckoutWorkbench.vue'

const cart: Cart = {
  storeId: 1,
  storeName: 'QuickBite Central Kitchen',
  storeOpen: true,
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
  subtotal: 76,
  totalQuantity: 3,
}

const address: CustomerAddress = {
  addressId: 1,
  label: 'Home',
  recipientName: 'Alex Morgan',
  recipientPhone: '13800001001',
  city: 'Shanghai',
  addressLine: '88 West Nanjing Road, Apt 602',
  latitude: 31.2331,
  longitude: 121.4669,
  isDefault: true,
  createdAt: '2026-12-26T04:00:00Z',
  updatedAt: '2026-12-26T04:00:00Z',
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
      if (url === '/api/addresses') {
        return jsonResponse({ code: 0, message: 'ok', data: [address] })
      }
      return jsonResponse({ code: 0, message: 'ok', data: cart })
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

  it('creates a delivery address with coordinates when none exist', async () => {
    const newAddress: CustomerAddress = {
      addressId: 9,
      label: 'Family',
      recipientName: 'Alex Morgan',
      recipientPhone: '13800001001',
      city: 'Shanghai',
      addressLine: '9 Test Lane',
      latitude: 31.22,
      longitude: 121.48,
      isDefault: true,
      createdAt: '2026-12-27T05:00:00Z',
      updatedAt: '2026-12-27T05:00:00Z',
    }
    let saved = false
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url === '/api/addresses' && init?.method === 'POST') {
        saved = true
        return jsonResponse({ code: 0, message: 'ok', data: newAddress }, 201)
      }
      if (url === '/api/addresses') {
        return jsonResponse({ code: 0, message: 'ok', data: saved ? [newAddress] : [] })
      }
      return jsonResponse({ code: 0, message: 'ok', data: cart })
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

    await vi.waitFor(() => expect(wrapper.text()).toContain('No saved addresses'))
    await wrapper.get('input[name="checkout-address-label"]').setValue('Family')
    await wrapper.get('input[name="checkout-recipient-name"]').setValue('Alex Morgan')
    await wrapper.get('input[name="checkout-recipient-phone"]').setValue('13800001001')
    await wrapper.get('input[name="checkout-city"]').setValue('Shanghai')
    await wrapper.get('input[name="checkout-address-line"]').setValue('9 Test Lane')
    await wrapper.get('input[name="checkout-address-latitude"]').setValue('31.22')
    await wrapper.get('input[name="checkout-address-longitude"]').setValue('121.48')
    await wrapper.get('form.qb-checkout__address-form').trigger('submit')
    await flushPromises()

    const addressCall = fetchMock.mock.calls.find(
      ([url, init]) => String(url) === '/api/addresses' && init?.method === 'POST',
    )
    expect(JSON.parse(String(addressCall?.[1]?.body))).toEqual({
      label: 'Family',
      recipientName: 'Alex Morgan',
      recipientPhone: '13800001001',
      city: 'Shanghai',
      addressLine: '9 Test Lane',
      latitude: 31.22,
      longitude: 121.48,
    })
    await vi.waitFor(() => expect(wrapper.text()).toContain('Family'))
  })
})
