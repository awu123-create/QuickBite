<script setup lang="ts">
import { MerchantMenuWorkbench } from '@/features/merchant-menu'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

const route = useRoute()
const router = useRouter()
const storeIdSchema = z.coerce.number().int().positive()

function firstQueryValue(value: unknown): unknown {
  return Array.isArray(value) ? value[0] : value
}

const storeId = computed<number | null>(() => {
  const result = storeIdSchema.safeParse(firstQueryValue(route.query.storeId))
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

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}
</script>

<template>
  <div class="qb-page">
    <MerchantMenuWorkbench
      :store-id="storeId"
      @update:store-id="updateStoreId"
      @sign-in="openSignIn"
    />
  </div>
</template>
