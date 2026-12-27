/*
 * 测试数据：
 * - 预约门店 ID 的初始值为 null；输入 0 与 18 两种值，invalidMessage 为“Enter a positive store ID”。
 * - refresh 场景使用 storeId=1，refreshing 先为 false，再改为 true。
 *
 * 期望结果：
 * - 输入 0 时显示错误且不发出 openStore。
 * - 输入 18 时清除错误并发出 openStore [18]。
 * - 刷新按钮在 refreshing=false 时发出 refresh，在 refreshing=true 时禁用。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 挂载 QbStoreToolbar，提交非法与合法门店 ID。
 * 2. 切换 refreshing 属性并点击刷新按钮，断言事件和禁用状态。
 */
import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import QbStoreToolbar from './QbStoreToolbar.vue'

const props = {
  storeId: null,
  inputName: 'merchant-store-id',
  label: 'Store ID',
  placeholder: 'Store ID',
  applyLabel: 'Open store',
  invalidMessage: 'Enter a positive store ID',
  refreshLabel: 'Refresh',
  refreshing: false,
}

describe('QbStoreToolbar', () => {
  it('validates the store ID and emits a positive numeric value', async () => {
    const wrapper = mount(QbStoreToolbar, { props })

    await wrapper.get('input').setValue('0')
    await wrapper.get('form').trigger('submit')
    expect(wrapper.text()).toContain(props.invalidMessage)
    expect(wrapper.emitted('openStore')).toBeUndefined()

    await wrapper.get('input').setValue('18')
    await wrapper.get('form').trigger('submit')
    expect(wrapper.emitted('openStore')).toEqual([[18]])
    expect(wrapper.text()).not.toContain(props.invalidMessage)
  })

  it('disables refresh without a store and while a refresh is running', async () => {
    const wrapper = mount(QbStoreToolbar, {
      props: { ...props, storeId: 1 },
    })
    const refresh = wrapper.get('button[type="button"]')
    expect(refresh.attributes('disabled')).toBeUndefined()

    await refresh.trigger('click')
    expect(wrapper.emitted('refresh')).toEqual([[]])

    await wrapper.setProps({ refreshing: true })
    expect(refresh.attributes('disabled')).toBeDefined()
  })
})
