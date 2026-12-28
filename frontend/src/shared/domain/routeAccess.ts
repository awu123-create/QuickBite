import type { AuthUser } from '@/shared/api/generated/models'
import { UserRole } from '@/shared/api/generated/models/userRole'

function isPathPrefix(path: string, prefix: string): boolean {
  return path === prefix || path.startsWith(`${prefix}/`)
}

function pathnameOf(path: string): string {
  return path.split(/[?#]/, 1)[0] ?? ''
}

export function safeRedirectPath(value: unknown): string | null {
  const raw = Array.isArray(value) ? value[0] : value
  if (
    typeof raw !== 'string' ||
    !raw.startsWith('/') ||
    raw.startsWith('//') ||
    raw.startsWith('/login')
  ) {
    return null
  }
  return raw
}

export function defaultRouteForRole(role: UserRole): string {
  if (role === UserRole.MERCHANT) return '/merchant/orders'
  if (role === UserRole.COURIER) return '/courier'
  return '/orders'
}

export function canRoleAccessPath(role: UserRole, path: string): boolean {
  const pathname = pathnameOf(path)
  if (pathname === '/' || pathname === '/health' || pathname === '/profile') return true

  if (role === UserRole.CUSTOMER) {
    return (
      isPathPrefix(pathname, '/stores') ||
      pathname === '/checkout' ||
      isPathPrefix(pathname, '/pay') ||
      isPathPrefix(pathname, '/orders')
    )
  }
  if (role === UserRole.MERCHANT) {
    return (
      isPathPrefix(pathname, '/merchant/orders') ||
      isPathPrefix(pathname, '/merchant/menu') ||
      isPathPrefix(pathname, '/merchant/stores') ||
      isPathPrefix(pathname, '/merchant/analytics')
    )
  }
  if (role === UserRole.COURIER) return isPathPrefix(pathname, '/courier')
  return false
}

export function resolvePostLoginDestination(
  user: Pick<AuthUser, 'role'>,
  redirect: unknown,
): string {
  const safeRedirect = safeRedirectPath(redirect)
  if (safeRedirect && canRoleAccessPath(user.role, safeRedirect)) return safeRedirect
  return defaultRouteForRole(user.role)
}
