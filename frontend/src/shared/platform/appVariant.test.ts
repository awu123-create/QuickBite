/*
 * 测试数据：
 * - 原生插件返回 customer、courier、merchant 或未知角色名。
 * - 非原生浏览器环境不调用插件。
 *
 * 期望结果：
 * - 三个 flavor 名称分别映射为 CUSTOMER、COURIER、MERCHANT。
 * - 未知角色或非原生环境保持无角色限制。
 * - 共运行 5 个测试，期望 5 个通过。
 *
 * 测试过程：
 * 1. 使用 hoisted mock 替换 Capacitor 原生平台判断与插件调用。
 * 2. 每个场景重置模块后初始化变体，再断言允许与拒绝的角色。
 */
import { UserRole } from '@/shared/api/generated/models/userRole'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  isNativePlatform: vi.fn(),
  getRole: vi.fn(),
}))

vi.mock('@capacitor/core', () => ({
  Capacitor: {
    isNativePlatform: mocks.isNativePlatform,
  },
  registerPlugin: () => ({
    getRole: mocks.getRole,
  }),
}))

beforeEach(() => {
  vi.resetModules()
  mocks.isNativePlatform.mockReset()
  mocks.getRole.mockReset()
})

describe('app variant role', () => {
  it.each([
    ['customer', UserRole.CUSTOMER],
    ['courier', UserRole.COURIER],
    ['merchant', UserRole.MERCHANT],
  ])('maps %s to %s', async (variant, expectedRole) => {
    mocks.isNativePlatform.mockReturnValue(true)
    mocks.getRole.mockResolvedValue({ role: variant })
    const appVariant = await import('./appVariant')

    await appVariant.initializeAppVariant()

    expect(appVariant.isRoleAllowedForApp(expectedRole)).toBe(true)
    const otherRole = expectedRole === UserRole.CUSTOMER ? UserRole.COURIER : UserRole.CUSTOMER
    expect(appVariant.isRoleAllowedForApp(otherRole)).toBe(false)
  })

  it('does not query the native plugin in a browser', async () => {
    mocks.isNativePlatform.mockReturnValue(false)
    const appVariant = await import('./appVariant')

    await appVariant.initializeAppVariant()

    expect(mocks.getRole).not.toHaveBeenCalled()
    expect(appVariant.isRoleAllowedForApp(UserRole.CUSTOMER)).toBe(true)
    expect(appVariant.isRoleAllowedForApp(UserRole.COURIER)).toBe(true)
  })

  it('keeps all roles allowed when a native role is unknown', async () => {
    mocks.isNativePlatform.mockReturnValue(true)
    mocks.getRole.mockResolvedValue({ role: 'unknown' })
    const appVariant = await import('./appVariant')

    await appVariant.initializeAppVariant()

    expect(appVariant.isRoleAllowedForApp(UserRole.MERCHANT)).toBe(true)
  })
})
