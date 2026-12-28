import { useMerchantStoresQuery } from '@/features/merchant-stores'
import { ApiRequestError } from '@/shared/api/request'
import { computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

const storeIdSchema = z.coerce.number().int().positive()

function firstQueryValue(value: unknown): unknown {
  return Array.isArray(value) ? value[0] : value
}

export function useMerchantStoreSelection() {
  const route = useRoute()
  const router = useRouter()
  const storesQuery = useMerchantStoresQuery()
  const storesErrorStatus = computed<number | null>(() => {
    const error = storesQuery.error.value
    return error instanceof ApiRequestError ? error.status : null
  })
  const stores = computed(() => {
    if (storesQuery.isError.value) return []
    return storesQuery.data.value ?? []
  })

  const requestedStoreId = computed<number | null>(() => {
    const result = storeIdSchema.safeParse(firstQueryValue(route.query.storeId))
    return result.success ? result.data : null
  })

  const storeId = computed<number | null>(() => {
    const requested = requestedStoreId.value
    if (requested !== null && stores.value.some((store) => store.storeId === requested)) {
      return requested
    }
    return stores.value[0]?.storeId ?? null
  })

  watch(
    [requestedStoreId, () => storesQuery.data.value],
    ([requested, ownedStores]) => {
      if (!ownedStores?.length) return
      if (requested !== null && ownedStores.some((store) => store.storeId === requested)) return

      const firstStoreId = ownedStores[0]?.storeId
      if (firstStoreId === undefined) return
      void router.replace({
        query: {
          ...route.query,
          storeId: String(firstStoreId),
        },
      })
    },
    { immediate: true },
  )

  return { storesQuery, stores, storesErrorStatus, storeId }
}
