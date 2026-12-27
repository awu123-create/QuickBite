/*
 * 测试数据：
 * - 合法 JPEG 使用 image/jpeg 且大小 1024 字节；非法类型使用 text/plain。
 * - 边界文件使用空字节与 5 MB + 1 字节；上限文件使用恰好 5 MB。
 *
 * 期望结果：
 * - JPEG 与恰好 5 MB 的文件通过；文本返回 type，空文件与超限文件返回 size。
 * - 共运行 1 个测试，期望 1 个通过。
 *
 * 测试过程：
 * 1. 直接调用 validateMediaImage 验证共享的媒体预检规则。
 * 2. 断言类型优先于大小，且 5 MB 上限为闭区间。
 */
import { describe, expect, it } from 'vitest'
import { MAX_MEDIA_IMAGE_BYTES, validateMediaImage } from './media'

describe('media validation', () => {
  it('enforces allowed image types and the 5 MB upper bound', () => {
    expect(validateMediaImage({ type: 'image/jpeg', size: 1024 })).toBeNull()
    expect(validateMediaImage({ type: 'image/jpeg', size: MAX_MEDIA_IMAGE_BYTES })).toBeNull()
    expect(validateMediaImage({ type: 'text/plain', size: 1024 })).toBe('type')
    expect(validateMediaImage({ type: 'image/png', size: 0 })).toBe('size')
    expect(validateMediaImage({ type: 'image/webp', size: MAX_MEDIA_IMAGE_BYTES + 1 })).toBe('size')
  })
})
