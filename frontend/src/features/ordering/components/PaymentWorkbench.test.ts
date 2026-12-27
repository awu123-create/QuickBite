/*
 * 测试数据：
 * - 订单 2000 初始为 PENDING_PAYMENT，总额 76.00，门店 QuickBite Central Kitchen。
 * - 收银台选择 WALLET；POST /api/orders/2000/pay 后返回 PAID 与付款时间。
 *
 * 期望结果：
 * - 页面加载待付款订单并显示 CARD、WALLET、CASH 三种支付方式。
 * - 付款请求体为 `{"paymentMethod":"WALLET"}`，成功后发出 open-tracking [2000]。
 * - 共运行 1 个测试，期望 1 个通过。
 *
 * 测试过程：
 * 1. 使用 mock fetch 模拟待付款详情与付款成功响应，挂载 PaymentWorkbench。
 * 2. 等待订单渲染，选择 Wallet 并点击 Pay now。
 * 3. 断言付款 POST 请求体与跳转事件。
 */
import type { CustomerOrderDetail } from '@/shared/api/generated/models'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import PaymentWorkbench from './PaymentWorkbench.vue'

const pendingOrder: CustomerOrderDetail = {
  orderId: 2000,
  storeId: 1,
  storeName: 'QuickBite Central Kitchen',
  status: 'PENDING_PAYMENT',
  contactName: 'Alex Morgan',
  contactPhone: '13800001001',
  deliveryAddress: '88 West Nanjing Road, Apt 602, Shanghai',
  remark: null,
  totalAmount: 76,
  paymentMethod: null,
  paidAt: null,
  createdAt: '2026-12-27T05:00:00Z',
  updatedAt: '2026-12-27T05:00:00Z',
  items: [
    { orderItemId: 31, itemId: 1, itemName: 'Herb Chicken Rice', unitPrice: 32, quantity: 2 },
  ],
}

function jsonResponse(body: unknown): Response {
  return { ok: true, status: 200, json: async () => body } as Response
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('PaymentWorkbench', () => {
  it('pays the pending order with the selected payment method', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url.endsWith('/pay') && init?.method === 'POST') {
        return jsonResponse({
          code: 0,
          message: 'ok',
          data: {
            ...pendingOrder,
            status: 'PAID',
            paymentMethod: 'WALLET',
            paidAt: '2026-12-27T05:02:00Z',
          },
        })
      }
      return jsonResponse({ code: 0, message: 'ok', data: pendingOrder })
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(PaymentWorkbench, {
      props: { orderId: 2000 },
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

    await vi.waitFor(() => expect(wrapper.text()).toContain('Wallet'))
    const walletOption = wrapper
      .findAll('.qb-payment-option')
      .find((option) => option.text().includes('Wallet'))
    if (!walletOption) throw new Error('Wallet option was not found')
    await walletOption.trigger('click')

    const payButton = wrapper.findAll('button').find((button) => button.text().trim() === 'Pay now')
    if (!payButton) throw new Error('Pay button was not found')
    await payButton.trigger('click')
    await flushPromises()

    const payCall = fetchMock.mock.calls.find(
      ([url, init]) => String(url).endsWith('/pay') && init?.method === 'POST',
    )
    expect(JSON.parse(String(payCall?.[1]?.body))).toEqual({ paymentMethod: 'WALLET' })
    await vi.waitFor(() => expect(wrapper.emitted('open-tracking')).toEqual([[2000]]))
  })
})
