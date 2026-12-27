/*
 * 测试数据：
 * - 商家门店 1 的分类 7 为 Rice Bowls，初始菜品 11 为 Herb Chicken Rice、图片为 null、在售。
 * - 合法上传文件为 1 字节 image/png；上传接口返回 quickbite-media/items/1/uploaded.png，
 *   随后菜品 PATCH 请求把该受控路径写入菜单，并返回带图片的新 StoreMenu。
 * - 非法上传文件为 text/plain 文本，应在客户端拒绝且不发送请求。
 *
 * 期望结果：
 * - 合法图片依次触发 POST /api/files?purpose=MENU_ITEM&storeId=1 与菜品 PATCH，
 *   页面随后渲染 /api/files/items/1/uploaded.png。
 * - 非法类型显示本地化错误，不调用上传 API。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 使用按 URL 和方法分流的 mock fetch 挂载 MerchantMenuWorkbench。
 * 2. 给隐藏 file input 注入合法或非法 File，并派发 change 事件。
 * 3. 断言请求顺序、PATCH body、图片 src 或错误提示。
 */
import type { FileUploadResponse, StoreMenu } from '@/shared/api/generated/models'
import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import MerchantMenuWorkbench from './MerchantMenuWorkbench.vue'

const baseMenu: StoreMenu = {
  storeId: 1,
  name: 'QuickBite Central Kitchen',
  cuisineType: 'Chinese',
  description: 'Signature meals.',
  logoUrl: null,
  city: 'Shanghai',
  address: '18 People Road',
  phone: '021-55501001',
  openingHours: '10:00-22:00',
  isOpen: true,
  categories: [{ categoryId: 7, name: 'Rice Bowls', parentId: null, sortOrder: 1 }],
  items: [
    {
      itemId: 11,
      categoryId: 7,
      name: 'Herb Chicken Rice',
      description: 'Roasted chicken and rice.',
      price: 32,
      imageUrl: null,
      isAvailable: true,
    },
  ],
}

const imagePath = 'quickbite-media/items/1/uploaded.png'
const menuWithImage: StoreMenu = {
  ...baseMenu,
  items: baseMenu.items.map((item) => ({ ...item, imageUrl: imagePath })),
}

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response
}

function uploadResponse(): Response {
  const response: FileUploadResponse = {
    code: 0,
    message: 'ok',
    data: {
      path: imagePath,
      url: '/api/files/items/1/uploaded.png',
      contentType: 'image/png',
      size: 1,
    },
  }
  return jsonResponse(response, 201)
}

async function setSelectedFile(input: HTMLInputElement, file: File): Promise<void> {
  Object.defineProperty(input, 'files', {
    configurable: true,
    value: [file],
  })
  input.dispatchEvent(new Event('change'))
  await flushPromises()
}

function mountWorkbench() {
  return mount(MerchantMenuWorkbench, {
    props: { storeId: 1 },
    global: {
      plugins: [
        [
          VueQueryPlugin,
          {
            queryClient: new QueryClient({
              defaultOptions: { queries: { retry: false } },
            }),
          },
        ],
      ],
    },
  })
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('MerchantMenuWorkbench', () => {
  it('uploads a dish image and attaches the controlled path to the item', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url.endsWith('/api/merchant/stores/1/menu')) {
        return jsonResponse({ code: 0, message: 'ok', data: baseMenu })
      }
      if (url === '/api/files?purpose=MENU_ITEM&storeId=1' && init?.method === 'POST') {
        return uploadResponse()
      }
      if (url.endsWith('/api/merchant/stores/1/menu/items/11') && init?.method === 'PATCH') {
        return jsonResponse({ code: 0, message: 'ok', data: menuWithImage })
      }
      throw new Error(`Unexpected request: ${init?.method ?? 'GET'} ${url}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWorkbench()
    await vi.waitFor(() => expect(wrapper.text()).toContain('Herb Chicken Rice'))

    const input = wrapper.get('[data-item-id="11"] input[type="file"]').element
    if (!(input instanceof HTMLInputElement)) throw new Error('File input was not found')
    await setSelectedFile(input, new File([new Uint8Array([1])], 'dish.png', { type: 'image/png' }))

    await vi.waitFor(() =>
      expect(wrapper.get('[data-item-id="11"] img').attributes('src')).toBe(
        '/api/files/items/1/uploaded.png',
      ),
    )

    const patchCall = fetchMock.mock.calls.find(
      ([input, init]) =>
        String(input).endsWith('/api/merchant/stores/1/menu/items/11') && init?.method === 'PATCH',
    )
    expect(JSON.parse(String(patchCall?.[1]?.body))).toEqual({ imageUrl: imagePath })
  })

  it('rejects unsupported image types before calling the upload API', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      if (String(input).endsWith('/api/merchant/stores/1/menu')) {
        return jsonResponse({ code: 0, message: 'ok', data: baseMenu })
      }
      throw new Error(`Unexpected request: ${String(input)}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWorkbench()
    await vi.waitFor(() => expect(wrapper.text()).toContain('Herb Chicken Rice'))

    const input = wrapper.get('[data-item-id="11"] input[type="file"]').element
    if (!(input instanceof HTMLInputElement)) throw new Error('File input was not found')
    await setSelectedFile(input, new File(['notes'], 'notes.txt', { type: 'text/plain' }))

    expect(wrapper.text()).toContain('Choose a JPEG, PNG, or WebP image.')
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })
})
