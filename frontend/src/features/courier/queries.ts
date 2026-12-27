import type { CourierOrder, CourierProfile, DeliveryPoolItem } from '@/shared/api/generated/models'
import {
  getCourierProfile,
  getDeliveryPool,
  listCourierOrders,
} from '@/shared/api/generated/endpoints/courier/courier'
import { useQuery, type QueryClient } from '@tanstack/vue-query'

export const courierQueryKeys = {
  profile: ['courier', 'profile'] as const,
  pool: ['courier', 'delivery-pool'] as const,
  orders: ['courier', 'orders'] as const,
}

export function useCourierProfileQuery() {
  return useQuery<CourierProfile>({
    queryKey: courierQueryKeys.profile,
    queryFn: async ({ signal }) => (await getCourierProfile({ signal })).data,
    staleTime: 15_000,
  })
}

export function useDeliveryPoolQuery() {
  return useQuery<DeliveryPoolItem[]>({
    queryKey: courierQueryKeys.pool,
    queryFn: async ({ signal }) => (await getDeliveryPool({ signal })).data,
    staleTime: 15_000,
  })
}

export function useCourierOrdersQuery() {
  return useQuery<CourierOrder[]>({
    queryKey: courierQueryKeys.orders,
    queryFn: async ({ signal }) => (await listCourierOrders({ signal })).data,
    staleTime: 15_000,
  })
}

export async function refreshDeliveryPoolSnapshot(
  queryClient: QueryClient,
  signal?: AbortSignal,
): Promise<DeliveryPoolItem[]> {
  const pool = (await getDeliveryPool({ signal })).data
  queryClient.setQueryData(courierQueryKeys.pool, pool)
  return pool
}

export async function refreshCourierOrdersSnapshot(
  queryClient: QueryClient,
  signal?: AbortSignal,
): Promise<CourierOrder[]> {
  const orders = (await listCourierOrders({ signal })).data
  queryClient.setQueryData(courierQueryKeys.orders, orders)
  return orders
}

export async function refreshCourierProfileSnapshot(
  queryClient: QueryClient,
  signal?: AbortSignal,
): Promise<CourierProfile> {
  const profile = (await getCourierProfile({ signal })).data
  queryClient.setQueryData(courierQueryKeys.profile, profile)
  return profile
}

export async function refreshCourierSnapshots(
  queryClient: QueryClient,
  signal?: AbortSignal,
): Promise<void> {
  await Promise.all([
    refreshDeliveryPoolSnapshot(queryClient, signal),
    refreshCourierOrdersSnapshot(queryClient, signal),
    refreshCourierProfileSnapshot(queryClient, signal),
  ])
}
