/*
 * 测试数据：
 * - GET /api/merchant/stores 初始返回门店 4 "First Store" 与门店 5 "Second Store"。
 * - 表单提交 East Branch / Shanghai / 100 East Road / 021-55501000 / 09:00-21:00，
 *   可选菜系和简介保持空白。
 * - 创建成功后再次查询返回新增的门店 6。
 *
 * 期望结果：
 * - 页面先展示当前商家拥有的门店列表。
 * - 创建请求提交裁剪后的必填字段，并把两个可选字段写为 null。
 * - 创建成功后出现门店 6 卡片，表单清空并显示成功提示。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 使用 mock fetch 分流门店列表与创建请求。
 * 2. 挂载 MerchantStoresWorkbench，填写并提交新增门店表单。
 * 3. 断言请求 body、重新查询后的门店卡片和成功状态。
 */
import type { MerchantStore } from '@/shared/api/generated/models'
import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import MerchantStoresWorkbench from './MerchantStoresWorkbench.vue'

const firstStore: MerchantStore = {
  storeId: 4,
  name: 'First Store',
  city: 'Shanghai',
  address: '4 First Road',
  phone: '021-55501004',
  openingHours: '09:00-20:00',
  isOpen: true,
}

const secondStore: MerchantStore = {
  storeId: 5,
  name: 'Second Store',
  city: 'Shanghai',
  address: '5 Second Road',
  phone: '021-55501005',
  openingHours: '10:00-21:00',
  isOpen: true,
}

const createdStore: MerchantStore = {
  storeId: 6,
  name: 'East Branch',
  city: 'Shanghai',
  address: '100 East Road',
  phone: '021-55501000',
  openingHours: '09:00-21:00',
  cuisineType: null,
  description: null,
  isOpen: true,
}

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response
}

function mountWorkbench() {
  return mount(MerchantStoresWorkbench, {
    global: {
      plugins: [
        [
          VueQueryPlugin,
          {
            queryClient: new QueryClient({
              defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
            }),
          },
        ],
      ],
    },
  })
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('MerchantStoresWorkbench', () => {
  it('lists owned stores and creates a new store for the account', async () => {
    let created = false
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      if (String(input).endsWith('/api/merchant/stores') && init?.method === 'POST') {
        created = true
        return jsonResponse({ code: 0, message: 'ok', data: createdStore }, 201)
      }
      if (String(input).endsWith('/api/merchant/stores')) {
        return jsonResponse({
          code: 0,
          message: 'ok',
          data: created ? [firstStore, secondStore, createdStore] : [firstStore, secondStore],
        })
      }
      throw new Error(`Unexpected request: ${init?.method ?? 'GET'} ${String(input)}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWorkbench()
    await vi.waitFor(() => expect(wrapper.text()).toContain('First Store'))
    expect(wrapper.text()).toContain('Second Store')

    await wrapper.get('input[name="store-create-name"]').setValue(' East Branch ')
    await wrapper.get('input[name="store-create-city"]').setValue(' Shanghai ')
    await wrapper.get('input[name="store-create-address"]').setValue(' 100 East Road ')
    await wrapper.get('input[name="store-create-phone"]').setValue(' 021-55501000 ')
    await wrapper.get('input[name="store-create-hours"]').setValue(' 09:00-21:00 ')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    await vi.waitFor(() => expect(wrapper.find('[data-store-id="6"]').exists()).toBe(true))
    expect(wrapper.text()).toContain('Store created.')

    const postCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(JSON.parse(String(postCall?.[1]?.body))).toEqual({
      name: 'East Branch',
      city: 'Shanghai',
      address: '100 East Road',
      phone: '021-55501000',
      openingHours: '09:00-21:00',
      cuisineType: null,
      description: null,
    })
  })

  it('rejects a store form with blank required fields before sending a request', async () => {
    const fetchMock = vi.fn(async () =>
      jsonResponse({ code: 0, message: 'ok', data: [firstStore] }),
    )
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWorkbench()
    await vi.waitFor(() => expect(wrapper.text()).toContain('First Store'))

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Complete all required store fields.')
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })
})
