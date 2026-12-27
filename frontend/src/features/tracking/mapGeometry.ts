export interface GeoPoint {
  latitude: number
  longitude: number
}

export function interpolatePoint(start: GeoPoint, end: GeoPoint, progress: number): GeoPoint {
  const clamped = Math.min(1, Math.max(0, progress))
  return {
    latitude: start.latitude + (end.latitude - start.latitude) * clamped,
    longitude: start.longitude + (end.longitude - start.longitude) * clamped,
  }
}
