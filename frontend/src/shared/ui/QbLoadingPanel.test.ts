/*
 * 测试数据：
 * - 默认卡片模式显示“Loading orders”。
 * - embedded 模式关闭 card，仅显示文本“Loading cart”。
 *
 * 期望结果：
 * - 两种模式均提供 role=status、aria-live=polite 和旋转图标。
 * - 默认模式带 qb-card，embedded 模式不带 qb-card。
 * - 共运行 1 个测试，期望 1 个通过。
 *
 * 测试过程：
 * 1. 分别以 card=true 与 card=false 挂载 QbLoadingPanel。
 * 2. 断言消息、可访问属性与卡片类名。
 */
import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import QbLoadingPanel from './QbLoadingPanel.vue'

describe('QbLoadingPanel', () => {
  it('renders accessible loading text with optional card framing', async () => {
    const wrapper = mount(QbLoadingPanel, {
      props: { message: 'Loading orders' },
    })

    expect(wrapper.attributes('role')).toBe('status')
    expect(wrapper.attributes('aria-live')).toBe('polite')
    expect(wrapper.classes()).toContain('qb-card')
    expect(wrapper.text()).toContain('Loading orders')
    expect(wrapper.find('svg').exists()).toBe(true)

    await wrapper.setProps({ card: false, message: 'Loading cart' })
    expect(wrapper.classes()).not.toContain('qb-card')
    expect(wrapper.text()).toContain('Loading cart')
  })
})
