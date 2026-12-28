/*
 * 测试数据：
 * - 顾客 redirect="/orders/1010?tab=timeline"，骑手 redirect="/orders"，顾客 redirect="/courier"。
 * - 商家 redirect="/merchant/menu?storeId=1"、"/merchant/stores" 与 "/merchant/analytics?storeId=1"；
 *   通用 redirect="/health"；外部地址使用 "//evil.example"。
 *
 * 期望结果：
 * - 角色允许的站内 redirect 原样保留；跨角色 redirect 被丢弃并回到角色默认页。
 * - 商家菜单和门店管理 redirect 在登录后保留；通用 /health 保留，协议相对地址被拒绝。
 * - 共运行 6 个测试，期望 6 个通过。
 *
 * 测试过程：
 * 1. 调用 resolvePostLoginDestination 模拟登录后的角色与 redirect 组合。
 * 2. 断言授权路径、跨角色回退与外部地址拒绝结果。
 */
import { UserRole } from '@/shared/api/generated/models/userRole'
import { describe, expect, it } from 'vitest'
import { resolvePostLoginDestination } from './routeAccess'

describe('post-login route access', () => {
  it('keeps an authorized customer tracking redirect', () => {
    expect(
      resolvePostLoginDestination({ role: UserRole.CUSTOMER }, '/orders/1010?tab=timeline'),
    ).toBe('/orders/1010?tab=timeline')
  })

  it('rejects redirects that belong to another role', () => {
    expect(resolvePostLoginDestination({ role: UserRole.COURIER }, '/orders')).toBe('/courier')
    expect(resolvePostLoginDestination({ role: UserRole.CUSTOMER }, '/courier')).toBe('/orders')
    expect(resolvePostLoginDestination({ role: UserRole.MERCHANT }, null)).toBe('/merchant/orders')
  })

  it('allows shared health and rejects protocol-relative redirects', () => {
    expect(resolvePostLoginDestination({ role: UserRole.CUSTOMER }, '/health')).toBe('/health')
    expect(resolvePostLoginDestination({ role: UserRole.COURIER }, '//evil.example')).toBe(
      '/courier',
    )
  })

  it('keeps the merchant workspace redirects', () => {
    expect(
      resolvePostLoginDestination({ role: UserRole.MERCHANT }, '/merchant/menu?storeId=1'),
    ).toBe('/merchant/menu?storeId=1')
    expect(resolvePostLoginDestination({ role: UserRole.MERCHANT }, '/merchant/stores')).toBe(
      '/merchant/stores',
    )
  })

  it('keeps the profile redirect for every role', () => {
    expect(resolvePostLoginDestination({ role: UserRole.CUSTOMER }, '/profile')).toBe('/profile')
    expect(resolvePostLoginDestination({ role: UserRole.MERCHANT }, '/profile')).toBe('/profile')
    expect(resolvePostLoginDestination({ role: UserRole.COURIER }, '/profile')).toBe('/profile')
  })

  it('keeps the merchant analytics workspace redirect', () => {
    expect(
      resolvePostLoginDestination({ role: UserRole.MERCHANT }, '/merchant/analytics?storeId=1'),
    ).toBe('/merchant/analytics?storeId=1')
  })
})
