import type {
  Cart,
  CustomerAddress,
  CustomerOrderDetail,
  StoreMenu,
  StoreSummary,
} from '@/shared/api/generated/models'
import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { fetchAddresses, fetchCart, fetchOrderDetail, fetchStoreMenu, fetchStores } from './api'

export const orderingQueryKeys = {
  stores: (city: string, keyword: string) => ['ordering', 'stores', city, keyword] as const,
  menu: (storeId: number) => ['ordering', 'menu', storeId] as const,
  cart: (storeId: number) => ['ordering', 'cart', storeId] as const,
  addresses: ['ordering', 'addresses'] as const,
  order: (orderId: number) => ['ordering', 'order', orderId] as const,
}

export function useStoreSearchQuery(city: Ref<string>, keyword: Ref<string>) {
  return useQuery<StoreSummary[]>({
    queryKey: computed(() => orderingQueryKeys.stores(city.value.trim(), keyword.value.trim())),
    queryFn: ({ signal }) =>
      fetchStores(
        {
          city: city.value.trim() || undefined,
          keyword: keyword.value.trim() || undefined,
        },
        signal,
      ),
    staleTime: 15_000,
  })
}

export function useStoreMenuQuery(storeId: Ref<number | null>) {
  return useQuery<StoreMenu>({
    queryKey: computed(() => orderingQueryKeys.menu(storeId.value ?? 0)),
    queryFn: ({ signal }) => {
      if (storeId.value === null) return Promise.reject(new Error('Invalid store ID'))
      return fetchStoreMenu(storeId.value, signal)
    },
    enabled: computed(() => storeId.value !== null),
    staleTime: 15_000,
  })
}

export function useCartQuery(storeId: Ref<number | null>) {
  return useQuery<Cart>({
    queryKey: computed(() => orderingQueryKeys.cart(storeId.value ?? 0)),
    queryFn: ({ signal }) => {
      if (storeId.value === null) return Promise.reject(new Error('Invalid store ID'))
      return fetchCart(storeId.value, signal)
    },
    enabled: computed(() => storeId.value !== null),
    staleTime: 0,
  })
}

export function useAddressesQuery() {
  return useQuery<CustomerAddress[]>({
    queryKey: orderingQueryKeys.addresses,
    queryFn: ({ signal }) => fetchAddresses(signal),
    staleTime: 15_000,
  })
}

export function useOrderDetailQuery(orderId: Ref<number | null>) {
  return useQuery<CustomerOrderDetail>({
    queryKey: computed(() => orderingQueryKeys.order(orderId.value ?? 0)),
    queryFn: ({ signal }) => {
      if (orderId.value === null) return Promise.reject(new Error('Invalid order ID'))
      return fetchOrderDetail(orderId.value, signal)
    },
    enabled: computed(() => orderId.value !== null),
    staleTime: 0,
    refetchOnMount: 'always',
  })
}
