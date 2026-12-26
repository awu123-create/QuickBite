import { Button } from '@ui-sdk/vue/button'
import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import QbState from './QbState.vue'

const stateCases = [
  { kind: 'empty', role: 'status' },
  { kind: 'error', role: 'alert' },
  { kind: 'forbidden', role: 'alert' },
] as const

describe('QbState', () => {
  it.each(stateCases)('announces $kind state with role $role', ({ kind, role }) => {
    const wrapper = mount(QbState, {
      props: { kind, title: '当前没有订单' },
    })

    expect(wrapper.attributes('role')).toBe(role)
    expect(wrapper.get('.qb-state__title').text()).toBe('当前没有订单')
  })

  it('renders a description only when one is provided', async () => {
    const wrapper = mount(QbState, {
      props: { kind: 'empty', title: '当前没有订单' },
    })

    expect(wrapper.find('.qb-state__description').exists()).toBe(false)

    await wrapper.setProps({ description: '新订单会显示在这里。' })
    expect(wrapper.get('.qb-state__description').text()).toBe('新订单会显示在这里。')
  })

  it('does not render an action without an action label', () => {
    const wrapper = mount(QbState, {
      props: { kind: 'error', title: '订单加载失败' },
    })

    expect(wrapper.findComponent(Button).exists()).toBe(false)
    expect(wrapper.find('button').exists()).toBe(false)
  })

  it('emits one argument-free action when the labelled native button is clicked', async () => {
    const wrapper = mount(QbState, {
      props: {
        kind: 'error',
        title: '订单加载失败',
        actionLabel: '重新加载',
      },
    })

    const button = wrapper.findComponent(Button)
    expect(button.text()).toBe('重新加载')
    expect(button.attributes('type')).toBe('button')
    expect(button.attributes('data-variant')).toBe('solid')

    await wrapper.get('button').trigger('click')
    expect(wrapper.emitted('action')).toEqual([[]])
  })
})
