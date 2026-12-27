<script setup lang="ts">
import { StoreOrderingWorkbench } from '@/features/ordering'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

const route = useRoute()
const router = useRouter()
const storeIdSchema = z.coerce.number().int().positive()
const storeId = computed<number | null>(() => {
  const result = storeIdSchema.safeParse(route.params.id)
  return result.success ? result.data : null
})

function backToStores(): void {
  void router.push('/')
}

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}

function openCheckout(storeIdValue: number): void {
  void router.push({ path: '/checkout', query: { storeId: String(storeIdValue) } })
}

function openOrders(): void {
  void router.push('/orders')
}
</script>

<template>
  <div class="qb-page">
    <StoreOrderingWorkbench
      :store-id="storeId"
      @back="backToStores"
      @sign-in="openSignIn"
      @checkout="openCheckout"
      @open-orders="openOrders"
    />
  </div>
</template>
