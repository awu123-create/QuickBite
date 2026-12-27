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

export interface QbStoreToolbarProps {
  storeId: number | null
  inputName: string
  label: string
  placeholder: string
  applyLabel: string
  invalidMessage: string
  refreshLabel: string
  refreshing: boolean
}

export interface QbStoreToolbarEmits {
  openStore: [storeId: number]
  refresh: []
}

export interface QbLoadingPanelProps {
  message: string
  card?: boolean
}
