<script setup lang="ts">
import { UserRole, useCurrentUserQuery } from '@/features/auth'
import { StoreSearchPanel } from '@/features/ordering'
import { locale } from '@/shared/i18n'
import { QbBadge } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, LogIn, Store, Truck } from '@lucide/vue'

interface HomeLabels {
  eyebrow: string
  title: string
  subtitle: string
  signedInAs: string
  signInTitle: string
  signInDescription: string
  signIn: string
  merchantTitle: string
  merchantDescription: string
  openMerchant: string
  courierTitle: string
  courierDescription: string
  openCourier: string
  roleCustomer: string
  roleMerchant: string
  roleCourier: string
}

const labels: Record<'en' | 'zh', HomeLabels> = {
  en: {
    eyebrow: 'QuickBite operations',
    title: 'Choose a workspace',
    subtitle: 'Open the live workflow available to the signed-in account.',
    signedInAs: 'Signed in as',
    signInTitle: 'Sign in to continue',
    signInDescription: 'Use a customer, merchant or courier account to open its workbench.',
    signIn: 'Sign in',
    merchantTitle: 'Merchant order workbench',
    merchantDescription: 'Accept paid orders, prepare food and mark them ready for pickup.',
    openMerchant: 'Open merchant workbench',
    courierTitle: 'Courier workspace',
    courierDescription: 'Browse the delivery pool and complete assigned deliveries.',
    openCourier: 'Open courier workspace',
    roleCustomer: 'Customer',
    roleMerchant: 'Merchant',
    roleCourier: 'Courier',
  },
  zh: {
    eyebrow: 'QuickBite 运营入口',
    title: '选择工作区',
    subtitle: '进入当前登录账号可用的实时业务页面。',
    signedInAs: '当前用户',
    signInTitle: '登录后继续',
    signInDescription: '使用顾客、商家或骑手账号进入对应工作台。',
    signIn: '去登录',
    merchantTitle: '商家订单工作台',
    merchantDescription: '接单备餐、标记出餐，并查看门店实时订单。',
    openMerchant: '打开商家工作台',
    courierTitle: '骑手工作台',
    courierDescription: '查看配送池并完成已分配的取送任务。',
    openCourier: '打开骑手工作台',
    roleCustomer: '顾客',
    roleMerchant: '商家',
    roleCourier: '骑手',
  },
}

const router = useRouter()
const route = useRoute()
const userQuery = useCurrentUserQuery()

const text = computed(() => labels[locale.value])
const user = computed(() => userQuery.data.value ?? null)
const roleLabel = computed(() => {
  if (!user.value) return ''
  if (user.value.role === UserRole.MERCHANT) return text.value.roleMerchant
  if (user.value.role === UserRole.COURIER) return text.value.roleCourier
  return text.value.roleCustomer
})
const city = computed(() => queryText(route.query.city, 60))
const keyword = computed(() => queryText(route.query.keyword, 80))

function queryText(value: unknown, maxLength: number): string {
  const raw = Array.isArray(value) ? value[0] : value
  if (typeof raw !== 'string') return ''
  return raw.trim().slice(0, maxLength)
}

function openSignIn(): void {
  void router.push('/login')
}

function openMerchantWorkspace(): void {
  void router.push('/merchant/orders')
}

function openCourierWorkspace(): void {
  void router.push('/courier')
}

function searchStores(nextCity: string, nextKeyword: string): void {
  void router.replace({
    query: {
      ...route.query,
      city: nextCity || undefined,
      keyword: nextKeyword || undefined,
    },
  })
}

function clearStoreSearch(): void {
  const query = { ...route.query }
  delete query.city
  delete query.keyword
  void router.replace({ query })
}

function openStore(storeId: number): void {
  void router.push(`/stores/${storeId}`)
}
</script>

<template>
  <StoreSearchPanel
    v-if="user?.role === 'CUSTOMER'"
    :city="city"
    :keyword="keyword"
    @search="searchStores"
    @clear="clearStoreSearch"
    @open-store="openStore"
  />

  <section v-else class="qb-page qb-home">
    <header class="qb-page-heading">
      <div>
        <p class="qb-eyebrow">{{ text.eyebrow }}</p>
        <h1 class="qb-page-heading__title">{{ text.title }}</h1>
        <p class="qb-page-heading__description">{{ text.subtitle }}</p>
      </div>
      <div v-if="user" class="qb-home__user">
        <span>{{ text.signedInAs }}</span>
        <strong>{{ user.fullName }}</strong>
        <QbBadge tone="info">{{ roleLabel }}</QbBadge>
      </div>
    </header>

    <div v-if="userQuery.isPending.value" class="qb-card qb-home__loading" role="status">
      <span class="qb-skeleton-line" />
      <span class="qb-skeleton-line qb-skeleton-line--short" />
    </div>

    <div v-else-if="!user" class="qb-home-grid">
      <article class="qb-card qb-home-card">
        <span class="qb-home-card__icon"><LogIn :size="21" aria-hidden="true" /></span>
        <div>
          <h2>{{ text.signInTitle }}</h2>
          <p>{{ text.signInDescription }}</p>
        </div>
        <Button
          type="button"
          class="qb-button qb-button--primary"
          data-variant="solid"
          @click="openSignIn"
        >
          <span>{{ text.signIn }}</span>
          <ArrowRight :size="16" aria-hidden="true" />
        </Button>
      </article>
    </div>

    <div v-else class="qb-home-grid">
      <article v-if="user.role === 'MERCHANT'" class="qb-card qb-home-card">
        <span class="qb-home-card__icon"><Store :size="21" aria-hidden="true" /></span>
        <div>
          <h2>{{ text.merchantTitle }}</h2>
          <p>{{ text.merchantDescription }}</p>
        </div>
        <Button
          type="button"
          class="qb-button qb-button--primary"
          data-variant="solid"
          @click="openMerchantWorkspace"
        >
          <Store :size="16" aria-hidden="true" />
          <span>{{ text.openMerchant }}</span>
        </Button>
      </article>

      <article v-if="user.role === 'COURIER'" class="qb-card qb-home-card">
        <span class="qb-home-card__icon"><Truck :size="21" aria-hidden="true" /></span>
        <div>
          <h2>{{ text.courierTitle }}</h2>
          <p>{{ text.courierDescription }}</p>
        </div>
        <Button
          type="button"
          class="qb-button qb-button--primary"
          data-variant="solid"
          @click="openCourierWorkspace"
        >
          <Truck :size="16" aria-hidden="true" />
          <span>{{ text.openCourier }}</span>
        </Button>
      </article>
    </div>
  </section>
</template>

<style scoped>
.qb-home {
  display: grid;
  gap: 1.5rem;
}

.qb-home__user {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 0.45rem;
  color: #52675c;
  font-size: 0.8rem;
}

.qb-home__user strong {
  color: var(--ui-foreground);
}

.qb-home-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 19rem), 1fr));
  gap: 1rem;
}

.qb-home-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 1rem;
}

.qb-home-card__icon {
  display: grid;
  place-items: center;
  width: 2.5rem;
  height: 2.5rem;
  border-radius: var(--ui-radius);
  background: #dff0e7;
  color: #17563f;
}

.qb-home-card h2 {
  margin: 0;
  font-size: 1rem;
}

.qb-home-card p {
  margin: 0.4rem 0 0;
  color: #52675c;
  font-size: 0.85rem;
  line-height: 1.65;
}

.qb-home-card form {
  width: 100%;
  margin-top: auto;
}

.qb-home__loading {
  display: grid;
  gap: 0.65rem;
}

.qb-skeleton-line {
  height: 0.75rem;
  border-radius: 999px;
  background: #e7ede9;
}

.qb-skeleton-line--short {
  width: 45%;
}

@media (max-width: 639px) {
  .qb-home__user {
    justify-content: flex-start;
  }
}
</style>
