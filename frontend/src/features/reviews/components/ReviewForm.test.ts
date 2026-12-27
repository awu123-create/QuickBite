/*
 * 测试数据：
 * - 未送达场景 orderId=1024、canReview=false。
 * - 无图评价使用 rating=5、comment="Hot and fast."、imageUrls=[]。
 * - 多图评价使用同一个 orderId，上传 1 个 image/png 文件；共用上传接口返回
 *   path=quickbite-media/reviews/2026/12/review.png 与同源 URL。
 * - 超限场景一次选择 7 个 image/jpeg 文件。
 *
 * 期望结果：
 * - 未送达时显示锁定说明。
 * - 无图评价提交 imageUrls=[] 并发出 submitted。
 * - 多图场景先 POST /api/files?purpose=REVIEW，再提交包含该受控 path 的评价。
 * - 7 张图片在客户端被 6 张上限拦截，不触发上传请求。
 * - 共运行 4 个测试，期望 4 个通过。
 *
 * 测试过程：
 * 1. 使用 Vue Query 插件挂载 ReviewForm，mock fetch 分流上传与评价接口。
 * 2. 通过评分控件、文本域和 file input 提交表单或超限文件。
 * 3. 断言请求体、图片预览 URL、错误提示与 emitted 数据。
 */
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ReviewForm from './ReviewForm.vue'

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response
}

function createTestQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

function setFiles(input: Element, files: File[]): void {
  Object.defineProperty(input, 'files', {
    configurable: true,
    value: files,
  })
}

describe('ReviewForm', () => {
  it('explains that reviews unlock after delivery', () => {
    const wrapper = mount(ReviewForm, {
      props: { orderId: 1024, canReview: false, reviewSubmitted: false },
      global: {
        plugins: [
          [
            VueQueryPlugin,
            {
              queryClient: createTestQueryClient(),
            },
          ],
        ],
      },
    })

    expect(wrapper.text()).toContain('Reviews can be submitted after the order is delivered.')
  })

  it('submits a rating and comment and emits the created review', async () => {
    const review = {
      orderId: 1024,
      rating: 5,
      comment: 'Hot and fast.',
      imageUrls: [],
      createdAt: '2026-12-26T06:30:00Z',
    }
    const fetchMock = vi.fn(async () => jsonResponse({ code: 0, message: 'ok', data: review }, 201))
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(ReviewForm, {
      props: { orderId: 1024, canReview: true, reviewSubmitted: false },
      global: {
        plugins: [
          [
            VueQueryPlugin,
            {
              queryClient: createTestQueryClient(),
            },
          ],
        ],
      },
    })

    const ratingButtons = wrapper.findAll('[role="radio"]')
    expect(ratingButtons.length).toBeGreaterThanOrEqual(5)
    await ratingButtons[4]?.trigger('click')
    await wrapper.get('textarea').setValue('Hot and fast.')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/orders/1024/reviews',
      expect.objectContaining({ method: 'POST' }),
    )
    expect(wrapper.emitted('submitted')?.[0]?.[0]).toEqual(review)
    expect(wrapper.text()).toContain('Review submitted. Thank you.')
  })

  it('uploads photos through the shared media API before submitting the review', async () => {
    const imagePath = 'quickbite-media/reviews/2026/12/review.png'
    const imageUrl = '/api/files/reviews/2026/12/review.png'
    const review = {
      orderId: 1024,
      rating: 5,
      comment: 'Great presentation.',
      imageUrls: [imagePath],
      createdAt: '2026-12-26T06:30:00Z',
    }
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url === '/api/files?purpose=REVIEW' && init?.method === 'POST') {
        return jsonResponse(
          {
            code: 0,
            message: 'ok',
            data: {
              path: imagePath,
              url: imageUrl,
              contentType: 'image/png',
              size: 1,
            },
          },
          201,
        )
      }
      if (url === '/api/orders/1024/reviews' && init?.method === 'POST') {
        return jsonResponse({ code: 0, message: 'ok', data: review }, 201)
      }
      throw new Error(`Unexpected request: ${init?.method ?? 'GET'} ${url}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mount(ReviewForm, {
      props: { orderId: 1024, canReview: true, reviewSubmitted: false },
      global: {
        plugins: [
          [
            VueQueryPlugin,
            {
              queryClient: createTestQueryClient(),
            },
          ],
        ],
      },
    })

    const input = wrapper.get('input[type="file"]')
    setFiles(input.element, [
      new File([new Uint8Array([0x89, 0x50, 0x4e, 0x47])], 'review.png', { type: 'image/png' }),
    ])
    await input.trigger('change')
    await flushPromises()

    await vi.waitFor(() =>
      expect(wrapper.get('.qb-review-photo-list img').attributes('src')).toBe(imageUrl),
    )

    const ratingButtons = wrapper.findAll('[role="radio"]')
    await ratingButtons[4]?.trigger('click')
    await wrapper.get('textarea').setValue('Great presentation.')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const submitCall = fetchMock.mock.calls.find(
      ([url, init]) => String(url) === '/api/orders/1024/reviews' && init?.method === 'POST',
    )
    expect(JSON.parse(String(submitCall?.[1]?.body))).toMatchObject({
      rating: 5,
      comment: 'Great presentation.',
      imageUrls: [imagePath],
    })
    expect(wrapper.emitted('submitted')?.[0]?.[0]).toEqual(review)
  })

  it('blocks more than six selected photos before uploading', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mount(ReviewForm, {
      props: { orderId: 1024, canReview: true, reviewSubmitted: false },
      global: {
        plugins: [
          [
            VueQueryPlugin,
            {
              queryClient: createTestQueryClient(),
            },
          ],
        ],
      },
    })
    const files = Array.from(
      { length: 7 },
      (_, index) =>
        new File([new Uint8Array([0xff, 0xd8, 0xff])], `photo-${index}.jpg`, {
          type: 'image/jpeg',
        }),
    )
    const input = wrapper.get('input[type="file"]')
    setFiles(input.element, files)
    await input.trigger('change')
    await flushPromises()

    expect(wrapper.text()).toContain('You can attach up to 6 photos to a review.')
    expect(fetchMock).not.toHaveBeenCalled()
  })
})
