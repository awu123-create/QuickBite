<script setup lang="ts">
import { MerchantStoresWorkbench } from '@/features/merchant-stores'
import { useRouter } from 'vue-router'

const router = useRouter()

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: '/merchant/stores' } })
}

function openOrders(storeId: number): void {
  void router.push({ path: '/merchant/orders', query: { storeId: String(storeId) } })
}

function openMenu(storeId: number): void {
  void router.push({ path: '/merchant/menu', query: { storeId: String(storeId) } })
}
</script>

<template>
  <div class="qb-page">
    <MerchantStoresWorkbench
      @open-orders="openOrders"
      @open-menu="openMenu"
      @sign-in="openSignIn"
    />
  </div>
</template>
