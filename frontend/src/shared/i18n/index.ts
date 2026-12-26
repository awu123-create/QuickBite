import { computed, readonly, ref, type ComputedRef, type Ref } from 'vue'
import { messages, type Locale, type MessageTexts } from './messages'

const LOCALE_STORAGE_KEY = 'quickbite-locale'

export function parseLocale(value: unknown): Locale | null {
  return value === 'en' || value === 'zh' ? value : null
}

function readStoredLocale(): Locale | null {
  try {
    return parseLocale(globalThis.localStorage.getItem(LOCALE_STORAGE_KEY))
  } catch {
    return null
  }
}

function syncDocumentLanguage(value: Locale): void {
  if (typeof document !== 'undefined') {
    document.documentElement.lang = value === 'zh' ? 'zh-CN' : 'en'
  }
}

const initialLocale = readStoredLocale() ?? 'en'
const currentLocale = ref<Locale>(initialLocale)

export const locale: Readonly<Ref<Locale>> = readonly(currentLocale)
export const t: ComputedRef<MessageTexts> = computed(() => messages[currentLocale.value])

export function setLocale(value: Locale): void {
  currentLocale.value = value
  syncDocumentLanguage(value)

  try {
    globalThis.localStorage.setItem(LOCALE_STORAGE_KEY, value)
  } catch {
    // The selected locale still applies when storage is unavailable.
  }
}

syncDocumentLanguage(initialLocale)
