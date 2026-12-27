import { describe, expect, it } from 'vitest'
import { createBoundingBox, interpolatePoint, pointPositionInBox } from './geocoding'

describe('tracking map geometry', () => {
  it('creates a padded bounding box and maps points into percentages', () => {
    const store = { latitude: 31.2, longitude: 121.4 }
    const destination = { latitude: 31.25, longitude: 121.5 }
    const box = createBoundingBox([store, destination])

    expect(box).not.toBeNull()
    if (!box) return
    expect(box.west).toBeLessThan(store.longitude)
    expect(box.east).toBeGreaterThan(destination.longitude)
    const position = pointPositionInBox(store, box)
    expect(position.left).toBeGreaterThan(0)
    expect(position.left).toBeLessThan(100)
    expect(position.top).toBeGreaterThan(0)
    expect(position.top).toBeLessThan(100)
  })

  it('interpolates a courier position and clamps progress', () => {
    const start = { latitude: 0, longitude: 0 }
    const end = { latitude: 10, longitude: 20 }
    expect(interpolatePoint(start, end, 0.5)).toEqual({ latitude: 5, longitude: 10 })
    expect(interpolatePoint(start, end, 2)).toEqual(end)
  })
})
