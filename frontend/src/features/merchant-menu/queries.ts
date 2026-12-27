import type { StoreMenu } from '@/shared/api/generated/models'
import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { fetchMerchantMenu } from './api'

export const merchantMenuKeys = {
  all: ['merchant-menu'] as const,
  store: (storeId: number) => ['merchant-menu', storeId] as const,
}

export function useMerchantMenuQuery(storeId: Ref<number | null>) {
  return useQuery<StoreMenu>({
    queryKey: computed(() => merchantMenuKeys.store(storeId.value ?? 0)),
    queryFn: ({ signal }) => {
      if (storeId.value === null) return Promise.reject(new Error('Invalid store ID'))
      return fetchMerchantMenu(storeId.value, signal)
    },
    enabled: computed(() => storeId.value !== null),
    staleTime: 15_000,
  })
}
