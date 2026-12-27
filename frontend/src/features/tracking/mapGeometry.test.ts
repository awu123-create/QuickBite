/*
 * 测试数据：
 * - 起点坐标 (0,0)，终点坐标 (10,20)，进度分别使用 0.5 与超界值 2。
 *
 * 期望结果：
 * - 0.5 进度返回中点 (5,10)，进度 2 被限制到终点 (10,20)。
 * - 共运行 1 个测试，期望 1 个通过。
 *
 * 测试过程：
 * 1. 直接调用 interpolatePoint 计算中点与越界进度结果。
 * 2. 使用深度相等断言坐标，不依赖浏览器或网络。
 */
import { describe, expect, it } from 'vitest'
import { interpolatePoint } from './mapGeometry'

describe('tracking map geometry', () => {
  it('interpolates a courier position and clamps progress', () => {
    const start = { latitude: 0, longitude: 0 }
    const end = { latitude: 10, longitude: 20 }
    expect(interpolatePoint(start, end, 0.5)).toEqual({ latitude: 5, longitude: 10 })
    expect(interpolatePoint(start, end, 2)).toEqual(end)
  })
})
