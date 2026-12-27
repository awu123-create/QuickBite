export { default as AuthPanel } from './components/AuthPanel.vue'
export { default as ProfileWorkbench } from './profile/components/ProfileWorkbench.vue'
export { authLabels, type AuthLabels } from './labels'
export type { AuthUser } from '@/shared/api/generated/models'
export { UserRole } from '@/shared/api/generated/models/userRole'
export {
  authQueryKeys,
  registerAccountAndSignIn,
  signInWithPassword,
  signOutCurrentUser,
  useCurrentUserQuery,
} from './queries'
