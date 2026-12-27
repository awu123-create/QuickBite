import type { StoreMenu } from '@/shared/api/generated/models'
import { getMerchantMenu } from '@/shared/api/generated/endpoints/merchant-menu/merchant-menu'
import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'

export const merchantMenuKeys = {
  all: ['merchant-menu'] as const,
  store: (storeId: number) => ['merchant-menu', storeId] as const,
}

export function useMerchantMenuQuery(storeId: Ref<number | null>) {
  return useQuery<StoreMenu>({
    queryKey: computed(() => merchantMenuKeys.store(storeId.value ?? 0)),
    queryFn: async ({ signal }) => {
      if (storeId.value === null) return Promise.reject(new Error('Invalid store ID'))
      return (await getMerchantMenu(storeId.value, { signal })).data
    },
    enabled: computed(() => storeId.value !== null),
    staleTime: 15_000,
  })
}
