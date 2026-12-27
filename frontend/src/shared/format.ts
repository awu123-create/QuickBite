import type { Locale } from '@/shared/i18n'

export function formatDateTime(value: string | null | undefined, locale: Locale): string {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value

  return new Intl.DateTimeFormat(locale === 'zh' ? 'zh-CN' : 'en-US', {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

export function formatMoney(value: number, locale: Locale): string {
  return new Intl.NumberFormat(locale === 'zh' ? 'zh-CN' : 'en-US', {
    style: 'currency',
    currency: 'CNY',
    minimumFractionDigits: 2,
  }).format(value)
}

export function mediaUrl(path: string | null | undefined): string | null {
  if (!path) return null
  const normalized = path.trim()
  if (normalized.startsWith('/api/files/items/') || normalized.startsWith('/api/files/reviews/')) {
    return normalized
  }

  const bucketPrefix = 'quickbite-media/'
  if (!normalized.startsWith(bucketPrefix)) return null
  const objectPath = normalized.slice(bucketPrefix.length)
  if (!objectPath.startsWith('items/') && !objectPath.startsWith('reviews/')) return null

  return `/api/files/${objectPath.split('/').map(encodeURIComponent).join('/')}`
}
