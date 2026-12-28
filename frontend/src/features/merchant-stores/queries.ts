import type { MerchantStore, MerchantStoreCreateRequest } from '@/shared/api/generated/models'
import {
  createMerchantStore,
  listMerchantStores,
} from '@/shared/api/generated/endpoints/merchant-stores/merchant-stores'
import { useQuery, type QueryClient } from '@tanstack/vue-query'

export const merchantStoreKeys = {
  all: ['merchant-stores'] as const,
}

export function useMerchantStoresQuery() {
  return useQuery<MerchantStore[]>({
    queryKey: merchantStoreKeys.all,
    queryFn: async ({ signal }) => (await listMerchantStores({ signal })).data,
    staleTime: 15_000,
  })
}

export async function createMerchantStoreCommand(
  queryClient: QueryClient,
  request: MerchantStoreCreateRequest,
): Promise<MerchantStore> {
  const store = (await createMerchantStore(request)).data
  await queryClient.invalidateQueries({ queryKey: merchantStoreKeys.all })
  return store
}
