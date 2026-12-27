<script setup lang="ts">
import { PaymentWorkbench } from '@/features/ordering'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { z } from 'zod'

const route = useRoute()
const router = useRouter()
const orderIdSchema = z.coerce.number().int().positive()
const orderId = computed<number | null>(() => {
  const result = orderIdSchema.safeParse(route.params.orderId)
  return result.success ? result.data : null
})

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}

function openOrders(): void {
  void router.push('/orders')
}

function openTracking(orderIdValue: number): void {
  void router.push(`/orders/${orderIdValue}`)
}
</script>

<template>
  <div class="qb-page">
    <PaymentWorkbench
      :order-id="orderId"
      @sign-in="openSignIn"
      @open-orders="openOrders"
      @open-tracking="openTracking"
    />
  </div>
</template>
