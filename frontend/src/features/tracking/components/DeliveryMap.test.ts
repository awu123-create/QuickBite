/*
 * 测试数据：
 * - 订单状态 DELIVERING，门店坐标 31.23/121.47，收货坐标 31.25/121.55，已分配并取餐。
 * - 成功场景由模拟 Nominatim 返回上述坐标；失败场景所有地理编码请求返回 HTTP 503。
 *
 * 期望结果：
 * - 使用 Leaflet 创建地图与 OSM 栅格瓦片层，并绘制 1 条折线与门店、收货、骑手 3 个点。
 * - DOM 中不存在 OSM embed iframe，也不调用 WebGL 上下文。
 * - 地理编码失败仍保留 Leaflet 栅格地图并显示路线定位失败提示。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 用 vi.mock 替换 Leaflet 图形 API，记录地图、瓦片、折线与圆点调用。
 * 2. 挂载 DeliveryMap，等待两次地理编码完成并断言地图图层。
 * 3. 再以失败 fetch 挂载，等待回退提示并确认地图仍初始化。
 */
import type { TrackingSnapshot } from '@/shared/api/generated/models'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import DeliveryMap from './DeliveryMap.vue'

const leafletMocks = vi.hoisted(() => {
  const element = { setAttribute: vi.fn() }
  const map = { fitBounds: vi.fn(), remove: vi.fn() }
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
    map,
    mapFactory: vi.fn(() => map),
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
  deliveryAddress: '321 Huaihai Middle Road',
  assignedAt: '2026-12-27T05:00:00Z',
  pickedUpAt: '2026-12-27T05:05:00Z',
  deliveredAt: null,
  canReview: false,
  reviewSubmitted: false,
}

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response
}

afterEach(() => {
  vi.clearAllMocks()
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('DeliveryMap', () => {
  it('renders a Leaflet raster map with route geometry and no iframe or WebGL renderer', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input)
        if (url.includes('QuickBite')) return jsonResponse([{ lat: '31.23', lon: '121.47' }])
        return jsonResponse([{ lat: '31.25', lon: '121.55' }])
      }),
    )

    const wrapper = mount(DeliveryMap, { props: { snapshot } })

    await vi.waitFor(() => expect(leafletMocks.circleMarker).toHaveBeenCalledTimes(3))
    await flushPromises()

    expect(leafletMocks.mapFactory).toHaveBeenCalledWith(
      expect.any(HTMLElement),
      expect.objectContaining({ center: [31.2304, 121.4737], zoom: 11 }),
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
    expect(leafletMocks.map.fitBounds).toHaveBeenCalled()
    expect(leafletMocks.element.setAttribute).toHaveBeenCalledWith('role', 'img')
    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.html().toLowerCase()).not.toContain('webgl')
  })

  it('keeps the Leaflet raster map when address geocoding fails', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => jsonResponse({ error: 'unavailable' }, 503)),
    )

    const wrapper = mount(DeliveryMap, { props: { snapshot } })

    await vi.waitFor(() =>
      expect(wrapper.text()).toContain(
        'The map could not locate these addresses. The route summary remains available.',
      ),
    )
    expect(leafletMocks.tileLayer).toHaveBeenCalledOnce()
    expect(leafletMocks.circleMarker).not.toHaveBeenCalled()
    expect(wrapper.find('iframe').exists()).toBe(false)
  })
})
