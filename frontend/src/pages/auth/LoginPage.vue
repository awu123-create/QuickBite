<script setup lang="ts">
import { AuthPanel, type AuthUser } from '@/features/auth'
import { resolvePostLoginDestination } from '@/shared/domain/routeAccess'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

function handleAuthenticated(user: AuthUser): void {
  void router.replace(resolvePostLoginDestination(user, route.query.redirect))
}
</script>

<template>
  <div class="qb-page">
    <AuthPanel @authenticated="handleAuthenticated" />
  </div>
</template>
