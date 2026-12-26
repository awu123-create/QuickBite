import { afterEach, describe, expect, it } from 'vitest'
import { locale, parseLocale, setLocale, t } from './index'
import { messages } from './messages'

afterEach(() => {
  setLocale('en')
  localStorage.clear()
})

describe('parseLocale', () => {
  it('accepts only supported locale strings', () => {
    expect(parseLocale('en')).toBe('en')
    expect(parseLocale('zh')).toBe('zh')
  })

  it.each(['EN', 'zh-CN', '', null, undefined, 0, {}, ['en']])(
    'rejects unsupported value %j',
    (value) => {
      expect(parseLocale(value)).toBeNull()
    },
  )
})

describe('locale selection', () => {
  it('applies Chinese text, document language, and stored preference', () => {
    setLocale('zh')

    expect(locale.value).toBe('zh')
    expect(t.value.online).toBe('API 与数据库连接正常')
    expect(document.documentElement.lang).toBe('zh-CN')
    expect(localStorage.getItem('quickbite-locale')).toBe('zh')
  })

  it('restores English text, document language, and stored preference', () => {
    setLocale('zh')
    setLocale('en')

    expect(locale.value).toBe('en')
    expect(t.value.online).toBe('API and database reachable')
    expect(document.documentElement.lang).toBe('en')
    expect(localStorage.getItem('quickbite-locale')).toBe('en')
  })
})

describe('messages', () => {
  it('provides the same message keys in both locales', () => {
    expect(Object.keys(messages.zh).sort()).toEqual(Object.keys(messages.en).sort())
  })
})
