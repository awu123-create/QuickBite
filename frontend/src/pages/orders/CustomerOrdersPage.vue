<script setup lang="ts">
import { CustomerOrdersList } from '@/features/customer-orders'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

function openOrder(orderId: number): void {
  void router.push(`/orders/${orderId}`)
}

function openPayment(orderId: number): void {
  void router.push(`/pay/${orderId}`)
}

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}
</script>

<template>
  <div class="qb-page">
    <CustomerOrdersList @open-order="openOrder" @open-payment="openPayment" @sign-in="openSignIn" />
  </div>
</template>
