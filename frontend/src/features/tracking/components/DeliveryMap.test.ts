/*
 * 测试数据：
 * - 订单状态 DELIVERING，后端直接提供门店坐标 31.23/121.47 与收货坐标 31.25/121.55。
 * - 异常场景后端返回非法收货纬度 200。
 *
 * 期望结果：
 * - 使用 Leaflet 创建地图与 OSM 栅格瓦片层，并绘制 1 条折线与门店、收货、骑手 3 个点。
 * - 组件不调用任何浏览器 fetch，DOM 中不存在 OSM embed iframe，也不调用 WebGL 上下文。
 * - 非法坐标仍保留 Leaflet 栅格地图并显示坐标不可用提示。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 用 vi.mock 替换 Leaflet 图形 API，记录地图、瓦片、折线与圆点调用。
 * 2. 挂载 DeliveryMap，直接断言后端坐标生成的图层且 fetch 未被调用。
 * 3. 再以越界坐标挂载，等待回退提示并确认地图仍初始化。
 */
import type { TrackingSnapshot } from '@/shared/api/generated/models'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import DeliveryMap from './DeliveryMap.vue'

const leafletMocks = vi.hoisted(() => {
  const element = { setAttribute: vi.fn() }
  const map = { fitBounds: vi.fn(), remove: vi.fn() }
  const bounds = {}
  const tileLayerLayer = { addTo: vi.fn() }
  tileLayerLayer.addTo.mockReturnValue(tileLayerLayer)
  const polylines = { addTo: vi.fn() }
  polylines.addTo.mockReturnValue(polylines)
  const routeLayers = { addTo: vi.fn(), clearLayers: vi.fn() }
  routeLayers.addTo.mockReturnValue(routeLayers)

  const makeMarker = () => {
    const marker = {
      addTo: vi.fn(),
      bindTooltip: vi.fn(),
      getElement: vi.fn(() => element),
    }
    marker.addTo.mockReturnValue(marker)
    marker.bindTooltip.mockReturnValue(marker)
    return marker
  }

  return {
    element,
    bounds,
    map,
    mapFactory: vi.fn(() => map),
    latLngBounds: vi.fn(() => bounds),
    tileLayer: vi.fn(() => tileLayerLayer),
    layerGroup: vi.fn(() => routeLayers),
    circleMarker: vi.fn(() => makeMarker()),
    polyline: vi.fn(() => polylines),
    routeLayers,
  }
})

vi.mock('leaflet', () => ({
  default: {
    map: leafletMocks.mapFactory,
    latLngBounds: leafletMocks.latLngBounds,
    tileLayer: leafletMocks.tileLayer,
    layerGroup: leafletMocks.layerGroup,
    circleMarker: leafletMocks.circleMarker,
    polyline: leafletMocks.polyline,
  },
}))

const snapshot: TrackingSnapshot = {
  orderId: 1011,
  storeId: 1,
  status: 'DELIVERING',
  storeName: 'QuickBite Central Kitchen',
  storeCity: 'Shanghai',
  storeAddress: '18 People Road, Huangpu',
  storeLatitude: 31.23,
  storeLongitude: 121.47,
  deliveryAddress: '321 Huaihai Middle Road',
  deliveryLatitude: 31.25,
  deliveryLongitude: 121.55,
  assignedAt: '2026-12-27T05:00:00Z',
  pickedUpAt: '2026-12-27T05:05:00Z',
  deliveredAt: null,
  canReview: false,
  reviewSubmitted: false,
}

afterEach(() => {
  vi.clearAllMocks()
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('DeliveryMap', () => {
  it('renders backend coordinates with Leaflet and never requests external geocoding', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(DeliveryMap, { props: { snapshot } })

    await vi.waitFor(() => expect(leafletMocks.circleMarker).toHaveBeenCalledTimes(3))
    await flushPromises()

    expect(leafletMocks.mapFactory).toHaveBeenCalledWith(
      expect.any(HTMLElement),
      expect.objectContaining({ center: [31.23, 121.47], zoom: 11 }),
    )
    expect(leafletMocks.tileLayer).toHaveBeenCalledWith(
      'https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',
      expect.objectContaining({ subdomains: 'abc', maxZoom: 19 }),
    )
    expect(leafletMocks.polyline).toHaveBeenCalledWith(
      [
        [31.23, 121.47],
        [31.25, 121.55],
      ],
      expect.objectContaining({ color: '#1f7a5c' }),
    )
    expect(leafletMocks.latLngBounds).toHaveBeenCalledWith([31.23, 121.47], [31.25, 121.55])
    expect(leafletMocks.map.fitBounds).toHaveBeenCalledWith(
      leafletMocks.bounds,
      expect.objectContaining({ padding: [36, 36] }),
    )
    expect(leafletMocks.map.fitBounds).toHaveBeenCalled()
    expect(leafletMocks.element.setAttribute).toHaveBeenCalledWith('role', 'img')
    expect(fetchMock).not.toHaveBeenCalled()
    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.html().toLowerCase()).not.toContain('webgl')
  })

  it('keeps the Leaflet raster map when backend coordinates are invalid', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(DeliveryMap, {
      props: { snapshot: { ...snapshot, deliveryLatitude: 200 } },
    })

    await vi.waitFor(() => expect(wrapper.text()).toContain('Map coordinates are unavailable.'))
    expect(leafletMocks.tileLayer).toHaveBeenCalledOnce()
    expect(fetchMock).not.toHaveBeenCalled()
    expect(wrapper.find('iframe').exists()).toBe(false)
  })
})
