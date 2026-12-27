import type { OrderStatus } from '@/shared/api/generated/models'

export interface SvgPoint {
  x: number
  y: number
}

export const TRACKING_SVG_WIDTH = 640
export const TRACKING_SVG_HEIGHT = 360
export const SIMULATED_DELIVERY_MINUTES = 30
export const MAX_IN_PROGRESS_RATIO = 0.95

export const STORE_ANCHOR: SvgPoint = { x: 86, y: 274 }
export const DELIVERY_ANCHOR: SvgPoint = { x: 558, y: 82 }
export const ROUTE_POINTS: readonly SvgPoint[] = [
  STORE_ANCHOR,
  { x: 190, y: 208 },
  { x: 320, y: 226 },
  { x: 446, y: 136 },
  DELIVERY_ANCHOR,
]

export function clampUnit(value: number): number {
  if (!Number.isFinite(value)) return 0
  return Math.min(1, Math.max(0, value))
}

export function pointAlongPolyline(points: readonly SvgPoint[], progress: number): SvgPoint {
  if (points.length === 0) return { x: 0, y: 0 }
  if (points.length === 1) return { ...points[0] }

  const segmentLengths: number[] = []
  let totalLength = 0
  for (let index = 1; index < points.length; index += 1) {
    const previous = points[index - 1]
    const current = points[index]
    const length = Math.hypot(current.x - previous.x, current.y - previous.y)
    segmentLengths.push(length)
    totalLength += length
  }
  if (totalLength === 0) return { ...points[0] }

  const target = clampUnit(progress) * totalLength
  let travelled = 0
  for (let index = 1; index < points.length; index += 1) {
    const segmentLength = segmentLengths[index - 1]
    if (travelled + segmentLength >= target) {
      const ratio = segmentLength === 0 ? 0 : (target - travelled) / segmentLength
      const previous = points[index - 1]
      const current = points[index]
      return {
        x: previous.x + (current.x - previous.x) * ratio,
        y: previous.y + (current.y - previous.y) * ratio,
      }
    }
    travelled += segmentLength
  }
  return { ...points[points.length - 1] }
}

export function simulatedCourierProgress(input: {
  status: OrderStatus
  assignedAt: string | null | undefined
  pickedUpAt: string | null | undefined
  nowMs: number
}): number | null {
  if (!input.assignedAt) return null
  if (input.status === 'DELIVERED') return 1
  if (input.status !== 'DELIVERING') return 0
  if (!input.pickedUpAt) return 0

  const pickedUpAt = Date.parse(input.pickedUpAt)
  if (!Number.isFinite(pickedUpAt)) return 0
  const elapsedMinutes = Math.max(0, (input.nowMs - pickedUpAt) / 60_000)
  return Math.min(MAX_IN_PROGRESS_RATIO, elapsedMinutes / SIMULATED_DELIVERY_MINUTES)
}

export function svgPointStyle(point: SvgPoint): {
  left: string
  top: string
} {
  return {
    left: `${(point.x / TRACKING_SVG_WIDTH) * 100}%`,
    top: `${(point.y / TRACKING_SVG_HEIGHT) * 100}%`,
  }
}
