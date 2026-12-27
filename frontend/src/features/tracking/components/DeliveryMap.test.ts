/*
 * 测试数据：
 * - 门店与收货地址使用固定 SVG 锚点，追踪快照不包含任何经纬度。
 * - 场景一：READY 且已分配骑手但未取餐，骑手应停在门店锚点。
 * - 场景二：DELIVERING，取餐时间距当前 15 分钟，处于 30 分钟模拟行程中点。
 * - 场景三：DELIVERED 时骑手应停在收货锚点；未分配骑手时不显示骑手标记。
 *
 * 期望结果：
 * - 组件渲染纯 SVG 路线，不创建 iframe、不请求外部地图服务、不出现 Leaflet 文本。
 * - 骑手标记随订单状态位于门店、路线中段或收货锚点。
 * - 已分配骑手时显示“非实时 GPS”的模拟说明。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 使用假时钟固定当前时间，挂载 DeliveryMap 并检查 SVG、iframe、fetch 与标记位置。
 * 2. 切换 DELIVERED 与未分配场景，断言骑手标记位置和显示状态。
 */
import type { TrackingSnapshot } from '@/shared/api/generated/models'
import { mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import DeliveryMap from './DeliveryMap.vue'

const baseSnapshot: TrackingSnapshot = {
  orderId: 1011,
  storeId: 1,
  status: 'READY',
  storeName: 'QuickBite Central Kitchen',
  storeCity: 'Shanghai',
  storeAddress: '18 People Road, Huangpu',
  deliveryAddress: '321 Huaihai Middle Road',
  assignedAt: '2026-12-27T05:00:00Z',
  pickedUpAt: null,
  deliveredAt: null,
  canReview: false,
  reviewSubmitted: false,
}

function stylePosition(wrapper: ReturnType<typeof mount>, selector: string) {
  const element = wrapper.get(selector).element as HTMLElement
  return {
    left: element.style.left,
    top: element.style.top,
  }
}

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('DeliveryMap', () => {
  it('renders a pure SVG route and moves the simulated courier from the store', async () => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-12-27T05:15:00Z'))
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(DeliveryMap, { props: { snapshot: baseSnapshot } })

    expect(wrapper.find('svg.qb-map__canvas').exists()).toBe(true)
    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.html().toLowerCase()).not.toContain('leaflet')
    expect(wrapper.html().toLowerCase()).not.toContain('openstreetmap')
    expect(stylePosition(wrapper, '.qb-map-marker--courier')).toEqual(
      stylePosition(wrapper, '.qb-map-marker--store'),
    )
    expect(wrapper.text()).toContain('not live GPS')
    expect(fetchMock).not.toHaveBeenCalled()

    const delivering: TrackingSnapshot = {
      ...baseSnapshot,
      status: 'DELIVERING',
      pickedUpAt: '2026-12-27T05:00:00Z',
    }
    await wrapper.setProps({ snapshot: delivering })

    expect(stylePosition(wrapper, '.qb-map-marker--courier').left).not.toBe(
      stylePosition(wrapper, '.qb-map-marker--store').left,
    )
    expect(stylePosition(wrapper, '.qb-map-marker--courier')).not.toEqual(
      stylePosition(wrapper, '.qb-map-marker--destination'),
    )
    wrapper.unmount()
  })

  it('stops the courier at delivery and hides it before assignment', async () => {
    const wrapper = mount(DeliveryMap, {
      props: {
        snapshot: { ...baseSnapshot, status: 'DELIVERED', deliveredAt: '2026-12-27T05:30:00Z' },
      },
    })

    expect(stylePosition(wrapper, '.qb-map-marker--courier')).toEqual(
      stylePosition(wrapper, '.qb-map-marker--destination'),
    )

    await wrapper.setProps({
      snapshot: {
        ...baseSnapshot,
        status: 'PREPARING',
        assignedAt: null,
      },
    })
    expect(wrapper.find('.qb-map-marker--courier').exists()).toBe(false)
    wrapper.unmount()
  })
})
