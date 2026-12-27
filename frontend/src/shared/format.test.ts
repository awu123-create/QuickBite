import { describe, expect, it } from 'vitest'
import { formatDateTime, formatMoney, mediaUrl } from './format'

describe('format helpers', () => {
  it('formats prices and invalid or missing timestamps safely', () => {
    expect(formatMoney(18.5, 'en')).toContain('18.50')
    expect(formatMoney(18.5, 'zh')).toContain('18.50')
    expect(formatDateTime(null, 'en')).toBe('-')
    expect(formatDateTime('not-a-date', 'zh')).toBe('not-a-date')
  })

  it('maps controlled media references to same-origin image URLs', () => {
    expect(mediaUrl('quickbite-media/items/2/dish.jpg')).toBe('/api/files/items/2/dish.jpg')
    expect(mediaUrl('quickbite-media/reviews/2026/12/review.webp')).toBe(
      '/api/files/reviews/2026/12/review.webp',
    )
    expect(mediaUrl('/api/files/items/1/seed.jpg')).toBe('/api/files/items/1/seed.jpg')
    expect(mediaUrl('https://example.com/image.jpg')).toBeNull()
    expect(mediaUrl(null)).toBeNull()
  })
})
