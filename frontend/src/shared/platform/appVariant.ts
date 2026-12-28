import { UserRole } from '@/shared/api/generated/models/userRole'
import { Capacitor, registerPlugin } from '@capacitor/core'
import { readonly, ref, type Ref } from 'vue'

interface AppVariantPlugin {
  getRole(): Promise<{ role: string }>
}

const appVariantPlugin = registerPlugin<AppVariantPlugin>('AppVariant')
const expectedRole = ref<UserRole | null>(null)

export const appVariantRole: Readonly<Ref<UserRole | null>> = readonly(expectedRole)

function parseRole(value: string | null | undefined): UserRole | null {
  switch (value?.trim().toLowerCase()) {
    case 'customer':
      return UserRole.CUSTOMER
    case 'courier':
      return UserRole.COURIER
    case 'merchant':
      return UserRole.MERCHANT
    default:
      return null
  }
}

export async function initializeAppVariant(): Promise<void> {
  if (!Capacitor.isNativePlatform()) return
  try {
    const { role } = await appVariantPlugin.getRole()
    expectedRole.value = parseRole(role)
  } catch {
    expectedRole.value = null
  }
}

export function isRoleAllowedForApp(role: UserRole): boolean {
  return expectedRole.value === null || expectedRole.value === role
}
