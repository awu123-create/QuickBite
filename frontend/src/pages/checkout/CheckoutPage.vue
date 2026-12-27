<script setup lang="ts">
import { CheckoutWorkbench } from '@/features/ordering'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

const route = useRoute()
const router = useRouter()
const storeIdSchema = z.coerce.number().int().positive()
const storeId = computed<number | null>(() => {
  const raw = Array.isArray(route.query.storeId) ? route.query.storeId[0] : route.query.storeId
  const result = storeIdSchema.safeParse(raw)
  return result.success ? result.data : null
})

function backToMenu(): void {
  if (storeId.value === null) {
    void router.push('/')
    return
  }
  void router.push(`/stores/${storeId.value}`)
}

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}

function openPayment(orderId: number): void {
  void router.push(`/pay/${orderId}`)
}
</script>

<template>
  <div class="qb-page">
    <CheckoutWorkbench
      :store-id="storeId"
      @back="backToMenu"
      @sign-in="openSignIn"
      @created="openPayment"
    />
  </div>
</template>
