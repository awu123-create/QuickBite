import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import QbBadge from './QbBadge.vue'
import { BADGE_TONES } from './types'

describe('QbBadge', () => {
  it('renders slot text with the neutral tone by default', () => {
    const wrapper = mount(QbBadge, {
      slots: { default: '待处理' },
    })

    const badge = wrapper.get('span.qb-badge')
    expect(badge.text()).toBe('待处理')
    expect(badge.classes()).toContain('qb-badge--neutral')
    expect(badge.attributes('data-tone')).toBe('neutral')
  })

  it.each(BADGE_TONES)('exposes the %s tone through class and data attributes', (tone) => {
    const wrapper = mount(QbBadge, {
      props: { tone },
      slots: { default: tone },
    })

    const badge = wrapper.get('span.qb-badge')
    expect(badge.classes()).toContain(`qb-badge--${tone}`)
    expect(badge.attributes('data-tone')).toBe(tone)
    expect(badge.text()).toBe(tone)
  })
})
