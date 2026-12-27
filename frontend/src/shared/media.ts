export const MAX_MEDIA_IMAGE_BYTES = 5 * 1024 * 1024
export const MAX_REVIEW_IMAGES = 6

const ACCEPTED_IMAGE_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp'])

export type MediaImageValidation = 'type' | 'size' | null

export function validateMediaImage(file: Pick<File, 'type' | 'size'>): MediaImageValidation {
  if (!ACCEPTED_IMAGE_TYPES.has(file.type)) return 'type'
  if (file.size <= 0 || file.size > MAX_MEDIA_IMAGE_BYTES) return 'size'
  return null
}
