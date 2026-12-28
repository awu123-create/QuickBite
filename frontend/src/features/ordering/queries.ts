import type {
  Cart,
  CheckoutPreview,
  CustomerAddress,
  CustomerOrderDetail,
  StoreMenu,
  StoreSummary,
} from '@/shared/api/generated/models'
import { listCustomerAddresses } from '@/shared/api/generated/endpoints/customer-addresses/customer-addresses'
import { getCart } from '@/shared/api/generated/endpoints/cart/cart'
import {
  getCheckoutPreview,
  getCustomerOrder,
} from '@/shared/api/generated/endpoints/customer-orders/customer-orders'
import {
  getStoreMenu,
  searchStores,
} from '@/shared/api/generated/endpoints/store-catalog/store-catalog'
import { customerAddressesQueryKey } from '@/shared/domain/customerAddresses'
import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'

export const orderingQueryKeys = {
  stores: (city: string, keyword: string) => ['ordering', 'stores', city, keyword] as const,
  menu: (storeId: number) => ['ordering', 'menu', storeId] as const,
  cart: (storeId: number) => ['ordering', 'cart', storeId] as const,
  checkoutPreview: (storeId: number) => ['ordering', 'checkout-preview', storeId] as const,
  checkoutPreviewRoot: ['ordering', 'checkout-preview'] as const,
  addresses: customerAddressesQueryKey,
  order: (orderId: number) => ['ordering', 'order', orderId] as const,
}

export function useStoreSearchQuery(city: Ref<string>, keyword: Ref<string>) {
  return useQuery<StoreSummary[]>({
    queryKey: computed(() => orderingQueryKeys.stores(city.value.trim(), keyword.value.trim())),
    queryFn: async ({ signal }) =>
      (
        await searchStores(
          {
            city: city.value.trim() || undefined,
            keyword: keyword.value.trim() || undefined,
          },
          { signal },
        )
      ).data,
    staleTime: 15_000,
  })
}

export function useStoreMenuQuery(storeId: Ref<number | null>) {
  return useQuery<StoreMenu>({
    queryKey: computed(() => orderingQueryKeys.menu(storeId.value ?? 0)),
    queryFn: async ({ signal }) => {
      if (storeId.value === null) return Promise.reject(new Error('Invalid store ID'))
      return (await getStoreMenu(storeId.value, { signal })).data
    },
    enabled: computed(() => storeId.value !== null),
    staleTime: 15_000,
  })
}

export function useCartQuery(storeId: Ref<number | null>) {
  return useQuery<Cart>({
    queryKey: computed(() => orderingQueryKeys.cart(storeId.value ?? 0)),
    queryFn: async ({ signal }) => {
      if (storeId.value === null) return Promise.reject(new Error('Invalid store ID'))
      return (await getCart({ storeId: storeId.value }, { signal })).data
    },
    enabled: computed(() => storeId.value !== null),
    staleTime: 0,
  })
}

export function useCheckoutPreviewQuery(storeId: Ref<number | null>) {
  return useQuery<CheckoutPreview>({
    queryKey: computed(() => orderingQueryKeys.checkoutPreview(storeId.value ?? 0)),
    queryFn: async ({ signal }) => {
      if (storeId.value === null) return Promise.reject(new Error('Invalid store ID'))
      return (await getCheckoutPreview({ storeId: storeId.value }, { signal })).data
    },
    enabled: computed(() => storeId.value !== null),
    staleTime: 0,
    refetchOnMount: 'always',
  })
}

export function useAddressesQuery() {
  return useQuery<CustomerAddress[]>({
    queryKey: orderingQueryKeys.addresses,
    queryFn: async ({ signal }) => (await listCustomerAddresses({ signal })).data,
    staleTime: 15_000,
  })
}

export function useOrderDetailQuery(orderId: Ref<number | null>) {
  return useQuery<CustomerOrderDetail>({
    queryKey: computed(() => orderingQueryKeys.order(orderId.value ?? 0)),
    queryFn: async ({ signal }) => {
      if (orderId.value === null) return Promise.reject(new Error('Invalid order ID'))
      return (await getCustomerOrder(orderId.value, { signal })).data
    },
    enabled: computed(() => orderId.value !== null),
    staleTime: 0,
    refetchOnMount: 'always',
  })
}
