export interface GeoPoint {
  latitude: number
  longitude: number
}

export interface GeoBoundingBox {
  west: number
  south: number
  east: number
  north: number
}

interface NominatimResult {
  lat?: string
  lon?: string
}

export async function geocodeAddress(
  address: string,
  signal?: AbortSignal,
): Promise<GeoPoint | null> {
  const query = address.trim()
  if (!query || signal?.aborted) return null

  const requestController = new AbortController()
  const timeout = setTimeout(() => requestController.abort(), 5_000)
  const abortRequest = (): void => requestController.abort()
  signal?.addEventListener('abort', abortRequest, { once: true })

  try {
    const params = new URLSearchParams({
      format: 'jsonv2',
      limit: '1',
      q: query,
    })
    const response = await fetch(`https://nominatim.openstreetmap.org/search?${params}`, {
      signal: requestController.signal,
      headers: { Accept: 'application/json' },
    })
    if (!response.ok) return null
    const results = (await response.json()) as NominatimResult[]
    const first = results[0]
    if (!first?.lat || !first.lon) return null

    const latitude = Number(first.lat)
    const longitude = Number(first.lon)
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return null
    return { latitude, longitude }
  } catch {
    return null
  } finally {
    clearTimeout(timeout)
    signal?.removeEventListener('abort', abortRequest)
  }
}

export function createBoundingBox(points: readonly GeoPoint[]): GeoBoundingBox | null {
  if (points.length === 0) return null

  const latitudes = points.map((point) => point.latitude)
  const longitudes = points.map((point) => point.longitude)
  const minLatitude = Math.min(...latitudes)
  const maxLatitude = Math.max(...latitudes)
  const minLongitude = Math.min(...longitudes)
  const maxLongitude = Math.max(...longitudes)
  const latitudePadding = Math.max((maxLatitude - minLatitude) * 0.55, 0.008)
  const longitudePadding = Math.max((maxLongitude - minLongitude) * 0.55, 0.008)

  return {
    west: minLongitude - longitudePadding,
    east: maxLongitude + longitudePadding,
    south: minLatitude - latitudePadding,
    north: maxLatitude + latitudePadding,
  }
}

export function pointPositionInBox(
  point: GeoPoint,
  box: GeoBoundingBox,
): { left: number; top: number } {
  const width = Math.max(box.east - box.west, Number.EPSILON)
  const height = Math.max(box.north - box.south, Number.EPSILON)

  return {
    left: Math.min(100, Math.max(0, ((point.longitude - box.west) / width) * 100)),
    top: Math.min(100, Math.max(0, ((box.north - point.latitude) / height) * 100)),
  }
}

export function interpolatePoint(start: GeoPoint, end: GeoPoint, progress: number): GeoPoint {
  const clamped = Math.min(1, Math.max(0, progress))
  return {
    latitude: start.latitude + (end.latitude - start.latitude) * clamped,
    longitude: start.longitude + (end.longitude - start.longitude) * clamped,
  }
}
