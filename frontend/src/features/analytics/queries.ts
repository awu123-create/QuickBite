import type { MerchantAnalyticsSnapshot } from '@/shared/api/generated/models'
import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { fetchMerchantAnalytics } from './api'

export const analyticsQueryKeys = {
  all: ['analytics'] as const,
  snapshot: (storeId: number) => ['analytics', 'snapshot', storeId] as const,
}

export function useMerchantAnalyticsQuery(storeId: Ref<number | null>) {
  return useQuery<MerchantAnalyticsSnapshot>({
    queryKey: computed(() => analyticsQueryKeys.snapshot(storeId.value ?? 0)),
    queryFn: async ({ signal }) => {
      if (storeId.value === null || storeId.value <= 0) {
        return Promise.reject(new Error('Invalid store ID'))
      }
      return fetchMerchantAnalytics(storeId.value, signal)
    },
    enabled: computed(() => storeId.value !== null && storeId.value > 0),
    staleTime: 0,
  })
}
