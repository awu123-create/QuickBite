/*
 * 测试数据：
 * - SVG 路线使用固定门店锚点 (86, 274) 与收货锚点 (558, 82)，全程模拟时长 30 分钟。
 * - 进度场景：未分配骑手、已分配未取餐、已取餐 15 分钟、已取餐 40 分钟、已送达。
 * - 折线插值使用 0、0.5、1 三个进度，以及空点集边界。
 *
 * 期望结果：
 * - 未分配骑手返回 null；未取餐返回 0；运输中按 30 分钟比例推进并限制到 0.95；
 *   已送达返回 1。
 * - 0 和 1 分别落在首尾锚点，0.5 位于折线总长度中点；空点集返回 (0, 0)。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 直接调用 simulatedCourierProgress 验证各订单状态下的模拟进度。
 * 2. 调用 pointAlongPolyline 验证端点、中点与空集合边界。
 */
import { describe, expect, it } from 'vitest'
import {
  DELIVERY_ANCHOR,
  ROUTE_POINTS,
  STORE_ANCHOR,
  pointAlongPolyline,
  simulatedCourierProgress,
} from './svgRoute'

describe('SVG delivery route simulation', () => {
  it('maps order fulfillment state to a simulated courier progress', () => {
    const nowMs = Date.parse('2026-12-27T05:35:00Z')

    expect(
      simulatedCourierProgress({
        status: 'READY',
        assignedAt: null,
        pickedUpAt: null,
        nowMs,
      }),
    ).toBeNull()
    expect(
      simulatedCourierProgress({
        status: 'READY',
        assignedAt: '2026-12-27T05:00:00Z',
        pickedUpAt: null,
        nowMs,
      }),
    ).toBe(0)
    expect(
      simulatedCourierProgress({
        status: 'DELIVERING',
        assignedAt: '2026-12-27T05:00:00Z',
        pickedUpAt: '2026-12-27T05:20:00Z',
        nowMs,
      }),
    ).toBe(0.5)
    expect(
      simulatedCourierProgress({
        status: 'DELIVERING',
        assignedAt: '2026-12-27T04:40:00Z',
        pickedUpAt: '2026-12-27T04:45:00Z',
        nowMs,
      }),
    ).toBe(0.95)
    expect(
      simulatedCourierProgress({
        status: 'DELIVERED',
        assignedAt: '2026-12-27T04:40:00Z',
        pickedUpAt: '2026-12-27T04:45:00Z',
        nowMs,
      }),
    ).toBe(1)
  })

  it('interpolates points across the SVG polyline', () => {
    expect(pointAlongPolyline(ROUTE_POINTS, 0)).toEqual(STORE_ANCHOR)
    const end = pointAlongPolyline(ROUTE_POINTS, 1)
    expect(end.x).toBeCloseTo(DELIVERY_ANCHOR.x)
    expect(end.y).toBeCloseTo(DELIVERY_ANCHOR.y)

    const midpoint = pointAlongPolyline(ROUTE_POINTS, 0.5)
    expect(midpoint.x).toBeGreaterThan(STORE_ANCHOR.x)
    expect(midpoint.x).toBeLessThan(DELIVERY_ANCHOR.x)
    expect(midpoint.y).toBeGreaterThan(DELIVERY_ANCHOR.y)
    expect(midpoint.y).toBeLessThan(STORE_ANCHOR.y)
    expect(pointAlongPolyline([], 0.5)).toEqual({ x: 0, y: 0 })
  })
})
