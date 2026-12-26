export const BADGE_TONES = ['neutral', 'info', 'success', 'warning', 'danger'] as const

export type BadgeTone = (typeof BADGE_TONES)[number]

export interface QbBadgeProps {
  tone?: BadgeTone
}

export type StateKind = 'empty' | 'error' | 'forbidden'

export interface QbStateProps {
  kind: StateKind
  title: string
  description?: string
  actionLabel?: string
}

export interface QbStateEmits {
  action: []
}
