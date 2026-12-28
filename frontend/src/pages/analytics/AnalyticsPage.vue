<script setup lang="ts">
import { MerchantAnalyticsWorkbench } from '@/features/analytics'
import { useMerchantStoresQuery } from '@/features/merchant-stores'
import { ApiRequestError } from '@/shared/api/request'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

const route = useRoute()
const router = useRouter()
const storeIdSchema = z.coerce.number().int().positive()
const storesQuery = useMerchantStoresQuery()

function firstQueryValue(value: unknown): unknown {
  return Array.isArray(value) ? value[0] : value
}

const stores = computed(() => (storesQuery.isError.value ? [] : (storesQuery.data.value ?? [])))
const storesErrorStatus = computed<number | null>(() => {
  const error = storesQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})

const storeId = computed<number | null>(() => {
  const result = storeIdSchema.safeParse(firstQueryValue(route.query.storeId))
  const requested = result.success ? result.data : null
  if (requested !== null && stores.value.some((store) => store.storeId === requested)) {
    return requested
  }
  return stores.value[0]?.storeId ?? null
})

function updateStoreId(nextStoreId: number): void {
  void router.replace({
    query: {
      ...route.query,
      storeId: String(nextStoreId),
    },
  })
}

function openStores(): void {
  void router.push('/merchant/stores')
}

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}
</script>

<template>
  <div class="qb-page">
    <MerchantAnalyticsWorkbench
      :stores="stores"
      :stores-loading="storesQuery.isPending.value"
      :stores-error-status="storesErrorStatus"
      :store-id="storeId"
      @update:store-id="updateStoreId"
      @open-stores="openStores"
      @sign-in="openSignIn"
    />
  </div>
</template>
