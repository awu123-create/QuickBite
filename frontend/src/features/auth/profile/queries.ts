import type { CustomerAddress } from '@/shared/api/generated/models'
import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { fetchAddresses } from './api'

export const profileQueryKeys = {
  all: ['profile'] as const,
  addresses: ['profile', 'addresses'] as const,
}

export function useProfileAddressesQuery(enabled: Ref<boolean>) {
  return useQuery<CustomerAddress[]>({
    queryKey: profileQueryKeys.addresses,
    queryFn: ({ signal }) => fetchAddresses(signal),
    enabled: computed(() => enabled.value),
    staleTime: 15_000,
  })
}
