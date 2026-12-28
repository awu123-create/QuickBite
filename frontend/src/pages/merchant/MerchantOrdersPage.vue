<script setup lang="ts">
import {
  MerchantOrderFilterStatus as FILTER_STATUS,
  MerchantOrdersWorkbench,
  type MerchantOrderFilterStatus,
} from '@/features/merchant-orders'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'
import { useMerchantStoreSelection } from './useMerchantStoreSelection'

const route = useRoute()
const router = useRouter()
const { storesQuery, stores, storesErrorStatus, storeId } = useMerchantStoreSelection()

const statusSchema = z.enum(
  Object.values(FILTER_STATUS) as [MerchantOrderFilterStatus, ...MerchantOrderFilterStatus[]],
)

function firstQueryValue(value: unknown): unknown {
  return Array.isArray(value) ? value[0] : value
}

const status = computed<MerchantOrderFilterStatus | null>(() => {
  const result = statusSchema.safeParse(firstQueryValue(route.query.status))
  return result.success ? result.data : null
})

function updateStoreId(nextStoreId: number): void {
  void router.replace({
    query: {
      ...route.query,
      storeId: String(nextStoreId),
    },
  })
}

function updateStatus(nextStatus: MerchantOrderFilterStatus | null): void {
  const query = { ...route.query }
  if (nextStatus) {
    query.status = nextStatus
  } else {
    delete query.status
  }
  void router.replace({ query })
}

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}

function openStores(): void {
  void router.push('/merchant/stores')
}
</script>

<template>
  <div class="qb-page">
    <MerchantOrdersWorkbench
      :stores="stores"
      :stores-loading="storesQuery.isPending.value"
      :stores-error-status="storesErrorStatus"
      :store-id="storeId"
      :status="status"
      @update:store-id="updateStoreId"
      @update:status="updateStatus"
      @open-stores="openStores"
      @sign-in="openSignIn"
    />
  </div>
</template>
