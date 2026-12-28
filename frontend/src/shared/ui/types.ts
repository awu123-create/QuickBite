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

export interface StoreSelectorOption {
  storeId: number
  name: string
}

export interface QbStoreSelectorProps {
  stores: StoreSelectorOption[]
  storeId: number | null
  label: string
  placeholder: string
  loadingPlaceholder: string
  emptyPlaceholder: string
  refreshLabel: string
  manageLabel: string
  loading: boolean
  refreshing: boolean
}

export interface QbStoreSelectorEmits {
  'update:storeId': [storeId: number]
  refresh: []
  manageStores: []
}

export interface QbLoadingPanelProps {
  message: string
  card?: boolean
}
