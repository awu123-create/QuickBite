import { ApiRequestError } from '@/shared/api/request'
import type { AuthUser, LoginRequest, RegisterRequest } from '@/shared/api/generated/models'
import {
  getCurrentUser,
  login,
  logout,
  registerAccount,
} from '@/shared/api/generated/endpoints/auth/auth'
import { useQuery, type QueryClient } from '@tanstack/vue-query'

export const authQueryKeys = {
  current: ['auth', 'current'] as const,
}

function isUnauthorized(error: unknown): boolean {
  return error instanceof ApiRequestError && error.status === 401
}

export function useCurrentUserQuery() {
  return useQuery<AuthUser | null>({
    queryKey: authQueryKeys.current,
    queryFn: async ({ signal }) => {
      try {
        return (await getCurrentUser({ signal })).data
      } catch (error) {
        if (isUnauthorized(error)) return null
        throw error
      }
    },
    staleTime: 15_000,
  })
}

async function clearSessionQueries(queryClient: QueryClient): Promise<void> {
  const isBusinessQuery = (query: { queryKey: readonly unknown[] }) => query.queryKey[0] !== 'auth'
  await queryClient.cancelQueries({ predicate: isBusinessQuery })
  queryClient.removeQueries({ predicate: isBusinessQuery })
}

export async function signInWithPassword(
  queryClient: QueryClient,
  request: LoginRequest,
): Promise<AuthUser> {
  const user = (await login(request)).data
  await clearSessionQueries(queryClient)
  queryClient.setQueryData(authQueryKeys.current, user)
  return user
}

export async function registerAccountAndSignIn(
  queryClient: QueryClient,
  request: RegisterRequest,
): Promise<AuthUser> {
  const user = (await registerAccount(request)).data
  await clearSessionQueries(queryClient)
  queryClient.setQueryData(authQueryKeys.current, user)
  return user
}

export async function signOutCurrentUser(queryClient: QueryClient): Promise<void> {
  try {
    await logout()
  } finally {
    await clearSessionQueries(queryClient)
    queryClient.setQueryData(authQueryKeys.current, null)
  }
}
