<script setup lang="ts">
import { signOutCurrentUser, UserRole, useCurrentUserQuery } from '@/features/auth'
import { locale, setLocale, t } from '@/shared/i18n'
import { QbBadge } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { useQueryClient } from '@tanstack/vue-query'
import {
  ChartColumn,
  ClipboardList,
  House,
  LogIn,
  LogOut,
  Store,
  Truck,
  UserRound,
  UtensilsCrossed,
} from '@lucide/vue'
import { computed, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

const queryClient = useQueryClient()
const router = useRouter()
const currentUserQuery = useCurrentUserQuery()
const signingOut = ref(false)
const user = computed(() => currentUserQuery.data.value ?? null)

const roleLabel = computed(() => {
  if (!user.value) return ''
  if (user.value.role === UserRole.MERCHANT) return locale.value === 'zh' ? '商家' : 'Merchant'
  if (user.value.role === UserRole.COURIER) return locale.value === 'zh' ? '骑手' : 'Courier'
  return locale.value === 'zh' ? '顾客' : 'Customer'
})

const workspaceLinks = computed(() => {
  if (!user.value) return []
  const profileLink = { label: t.value.profile, to: '/profile', icon: UserRound }
  if (user.value.role === UserRole.MERCHANT) {
    return [
      { label: t.value.merchantOrders, to: '/merchant/orders', icon: ClipboardList },
      { label: t.value.merchantMenu, to: '/merchant/menu', icon: UtensilsCrossed },
      { label: t.value.merchantStores, to: '/merchant/stores', icon: Store },
      { label: t.value.merchantAnalytics, to: '/merchant/analytics', icon: ChartColumn },
      profileLink,
    ]
  }
  if (user.value.role === UserRole.COURIER) {
    return [{ label: t.value.courierWorkspace, to: '/courier', icon: Truck }, profileLink]
  }
  return [{ label: t.value.customerOrders, to: '/orders', icon: ClipboardList }, profileLink]
})

async function signOut(): Promise<void> {
  if (signingOut.value) return
  signingOut.value = true
  try {
    await signOutCurrentUser(queryClient)
    await router.push('/')
  } finally {
    signingOut.value = false
  }
}
</script>

<template>
  <div class="qb-shell">
    <a href="#main-content" class="qb-skip-link">{{ t.skipToContent }}</a>

    <header class="qb-shell-header">
      <div class="qb-shell-header__inner">
        <div class="qb-shell-brand">
          <span class="qb-shell-logo" aria-hidden="true">QB</span>
          <span class="qb-shell-name">QuickBite</span>
          <span class="qb-shell-workspace">{{ t.workspace }}</span>
        </div>

        <nav class="qb-shell-nav" :aria-label="t.navigation">
          <RouterLink
            to="/"
            class="qb-shell-link"
            active-class="qb-shell-link--active"
            exact-active-class="qb-shell-link--active"
          >
            <House :size="15" aria-hidden="true" />
            <span>{{ t.home }}</span>
          </RouterLink>
          <RouterLink
            v-for="link in workspaceLinks"
            :key="link.to"
            :to="link.to"
            class="qb-shell-link"
            active-class="qb-shell-link--active"
          >
            <component :is="link.icon" :size="15" aria-hidden="true" />
            <span>{{ link.label }}</span>
          </RouterLink>
        </nav>

        <div class="qb-shell-account">
          <div v-if="user" class="qb-shell-user">
            <div class="qb-shell-user__copy">
              <span>{{ user.fullName }}</span>
              <QbBadge tone="info">{{ roleLabel }}</QbBadge>
            </div>
            <Button
              type="button"
              class="qb-shell-icon-btn"
              :aria-label="t.signOut"
              :title="t.signOut"
              :disabled="signingOut"
              @click="signOut"
            >
              <LogOut :size="15" aria-hidden="true" />
            </Button>
          </div>

          <Button
            v-else-if="!currentUserQuery.isPending.value"
            type="button"
            class="qb-shell-sign-in"
            data-variant="solid"
            @click="router.push('/login')"
          >
            <LogIn :size="15" aria-hidden="true" />
            <span>{{ t.signIn }}</span>
          </Button>

          <div class="qb-locale-group" role="group" :aria-label="t.language">
            <Button
              type="button"
              class="qb-locale-btn"
              :data-variant="locale === 'en' ? 'solid' : 'outline'"
              :aria-pressed="locale === 'en'"
              @click="setLocale('en')"
            >
              EN
            </Button>
            <Button
              type="button"
              class="qb-locale-btn"
              :data-variant="locale === 'zh' ? 'solid' : 'outline'"
              :aria-pressed="locale === 'zh'"
              @click="setLocale('zh')"
            >
              中文
            </Button>
          </div>
        </div>
      </div>
    </header>

    <main id="main-content" class="qb-shell-main" tabindex="-1">
      <RouterView />
    </main>

    <footer class="qb-shell-footer">
      <span>QuickBite</span>
      <RouterLink to="/health" class="qb-shell-footer__link">
        <ClipboardList :size="14" aria-hidden="true" />
        {{ locale === 'zh' ? '运行状态' : 'Runtime status' }}
      </RouterLink>
    </footer>
  </div>
</template>
