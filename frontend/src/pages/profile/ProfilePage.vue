<script setup lang="ts">
import { ProfileWorkbench } from '@/features/auth'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

function openSignIn(): void {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}
</script>

<template>
  <div class="qb-page">
    <ProfileWorkbench @sign-in="openSignIn" />
  </div>
</template>
