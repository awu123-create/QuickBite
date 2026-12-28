import type { MerchantAnalyticsSnapshot } from '@/shared/api/generated/models'
import { setLocale } from '@/shared/i18n'
import { QbStoreSelector } from '@/shared/ui'
import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import MerchantAnalyticsWorkbench from './MerchantAnalyticsWorkbench.vue'

function buildSnapshot(storeId: number, revenue: number): MerchantAnalyticsSnapshot {
  const asOfDate = '2026-12-28'
  const days = Array.from({ length: 30 }, (_, index) => {
    const date = new Date(Date.UTC(2026, 11, 28 - (29 - index)))
    return {
      date: date.toISOString().slice(0, 10),
      orderCount: index % 5 === 0 ? 1 : 0,
      revenue: index % 5 === 0 ? 50 : 0,
    }
  })

  return {
    storeId,
    asOfDate,
    generatedAt: '2026-12-28T03:00:00Z',
    sales: {
      paidOrderCount: revenue > 0 ? 8 : 0,
      revenue,
      averageOrderValue: revenue > 0 ? revenue / 8 : null,
    },
    customerSales:
      revenue > 0 ? [{ userId: 1, customerName: 'Alex Morgan', orderCount: 3, revenue }] : [],
    unsoldItems: [],
    categoryHierarchy: [
      { categoryId: 7, categoryName: 'Rice Bowls', parentId: 1, parentName: 'Mains' },
    ],
    itemRevenue: [{ itemId: 2, itemName: 'Black Pepper Beef Rice', unitsSold: 6, revenue }],
    trend: { days, completedDeliveryCount: 6, averageDeliveryMinutes: 20.7 },
    aboveStoreAverageItems: [],
    categoryPremiumItems: [],
    audiences: {
      orderedOrReviewed: [{ userId: 1, customerName: 'Alex Morgan' }],
      orderedAndReviewed: [],
      orderedNotReviewed: [{ userId: 7, customerName: 'Morgan Li' }],
    },
    fulfillmentOrders: [
      {
        orderId: 1001,
        storeName: 'QuickBite Central Kitchen',
        customerName: 'Alex Morgan',
        status: 'DELIVERED',
        totalAmount: 76,
        paymentMethod: 'CARD',
        courierName: 'Drew Chen',
        pickedUpAt: '2026-12-28T02:00:00Z',
        deliveredAt: '2026-12-28T02:21:00Z',
        rating: 5,
      },
    ],
    fullCoverageCustomers: [{ userId: 1, customerName: 'Alex Morgan' }],
  }
}

function jsonResponse(payload: unknown, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function mountWorkbench(storeId: number | null) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return mount(MerchantAnalyticsWorkbench, {
    props: { storeId },
    global: {
      plugins: [[VueQueryPlugin, { queryClient }]],
    },
  })
}

describe('MerchantAnalyticsWorkbench', () => {
  beforeEach(() => {
    localStorage.clear()
    setLocale('en')
  })

  afterEach(() => {
    setLocale('en')
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('renders business cards and 30 trend bars without exposing SQL keywords', async () => {
    const fetchMock = vi.fn(async (_input: RequestInfo | URL) =>
      jsonResponse({ code: 0, message: 'ok', data: buildSnapshot(1, 510) }),
    )
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWorkbench(1)
    await vi.waitFor(() => expect(wrapper.find('[data-testid="kpi-revenue"]').exists()).toBe(true))

    expect(wrapper.get('[data-testid="kpi-paid-orders"]').text()).toContain('8')
    expect(wrapper.get('[data-testid="kpi-revenue"]').text()).toContain('510')
    expect(wrapper.findAll('[data-testid="trend-bar"]')).toHaveLength(30)
    expect(wrapper.text()).toContain('Top spending customers')
    expect(wrapper.text()).toContain('All-category regulars')
    expect(wrapper.get('[data-testid="analytics-content"]').text()).toContain('Delivered')
    expect(wrapper.get('[data-testid="analytics-content"]').text()).not.toContain('DELIVERED')
    expect(wrapper.text()).not.toMatch(/SELECT|UNION|INTERSECT|EXCEPT|Category \d/i)
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/merchant/stores/1/analytics')

    wrapper.getComponent(QbStoreSelector).vm.$emit('manageStores')
    expect(wrapper.emitted('openStores')).toHaveLength(1)
  })

  it('does not display the previous store data while switching storeId', async () => {
    let releaseStore2: ((value: Response) => void) | undefined
    const fetchMock = vi.fn((input: RequestInfo | URL) => {
      if (String(input).endsWith('/1/analytics')) {
        return Promise.resolve(
          jsonResponse({ code: 0, message: 'ok', data: buildSnapshot(1, 510) }),
        )
      }
      return new Promise<Response>((resolve) => {
        releaseStore2 = resolve
      })
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWorkbench(1)
    await vi.waitFor(() =>
      expect(wrapper.get('[data-testid="kpi-revenue"]').text()).toContain('510'),
    )

    await wrapper.setProps({ storeId: 2 })
    await flushPromises()

    expect(
      fetchMock.mock.calls.some((call) => String(call[0]) === '/api/merchant/stores/2/analytics'),
    ).toBe(true)
    expect(wrapper.find('[data-testid="analytics-content"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('510.00')

    releaseStore2?.(jsonResponse({ code: 0, message: 'ok', data: buildSnapshot(2, 210) }))
    await vi.waitFor(() =>
      expect(wrapper.get('[data-testid="kpi-revenue"]').text()).toContain('210'),
    )
  })

  it('renders Chinese labels when locale is zh', async () => {
    setLocale('zh')
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => jsonResponse({ code: 0, message: 'ok', data: buildSnapshot(1, 510) })),
    )

    const wrapper = mountWorkbench(1)
    await vi.waitFor(() => expect(wrapper.find('[data-testid="kpi-revenue"]').exists()).toBe(true))

    expect(wrapper.text()).toContain('门店经营看板')
    expect(wrapper.text()).toContain('已付款营收')
    expect(wrapper.text()).toContain('已送达')
    expect(wrapper.text()).not.toMatch(/SELECT|UNION|INTERSECT|EXCEPT/)
  })

  it('emits sign-in on 401 and shows forbidden state without sign-in on 403', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => jsonResponse({ code: 40100, message: 'Login required.', data: null }, 401)),
    )
    const unauthenticated = mountWorkbench(1)
    await vi.waitFor(() =>
      expect(unauthenticated.find('.qb-state[data-kind="forbidden"]').exists()).toBe(true),
    )
    await unauthenticated.get('.qb-state__action').trigger('click')
    expect(unauthenticated.emitted('sign-in')).toHaveLength(1)

    vi.stubGlobal(
      'fetch',
      vi.fn(async () => jsonResponse({ code: 40300, message: 'Denied.', data: null }, 403)),
    )
    const forbidden = mountWorkbench(1)
    await vi.waitFor(() => expect(forbidden.text()).toContain('Store access unavailable'))
    expect(forbidden.find('.qb-state__action').exists()).toBe(false)
  })
})
