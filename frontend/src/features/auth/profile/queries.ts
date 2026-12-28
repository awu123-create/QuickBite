import type { CustomerAddress } from '@/shared/api/generated/models'
import { customerAddressesQueryKey } from '@/shared/domain/customerAddresses'
import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { fetchAddresses } from './api'

export const profileQueryKeys = {
  all: ['profile'] as const,
  addresses: customerAddressesQueryKey,
}

export function useProfileAddressesQuery(enabled: Ref<boolean>) {
  return useQuery<CustomerAddress[]>({
    queryKey: profileQueryKeys.addresses,
    queryFn: ({ signal }) => fetchAddresses(signal),
    enabled: computed(() => enabled.value),
    staleTime: 15_000,
  })
}
