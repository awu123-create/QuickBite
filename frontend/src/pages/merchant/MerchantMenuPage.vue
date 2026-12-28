<script setup lang="ts">
import { MerchantMenuWorkbench } from '@/features/merchant-menu'
import { useRoute, useRouter } from 'vue-router'
import { useMerchantStoreSelection } from './useMerchantStoreSelection'

const route = useRoute()
const router = useRouter()
const { storesQuery, stores, storesErrorStatus, storeId } = useMerchantStoreSelection()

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

function openStores(): void {
  void router.push('/merchant/stores')
}
</script>

<template>
  <div class="qb-page">
    <MerchantMenuWorkbench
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
