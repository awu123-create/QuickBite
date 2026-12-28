<script setup lang="ts">
import type { MerchantAnalyticsSnapshot, MerchantStore } from '@/shared/api/generated/models'
import { ApiRequestError } from '@/shared/api/request'
import { orderStatusLabel, orderStatusTone } from '@/shared/domain/orderStatus'
import { formatMoney } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge, QbLoadingPanel, QbState, QbStoreSelector } from '@/shared/ui'
import { computed } from 'vue'
import { analyticsLabels } from '../labels'
import { useMerchantAnalyticsQuery } from '../queries'

const props = withDefaults(
  defineProps<{
    stores?: MerchantStore[]
    storesLoading?: boolean
    storesErrorStatus?: number | null
    storeId: number | null
  }>(),
  {
    stores: () => [],
    storesLoading: false,
    storesErrorStatus: null,
  },
)
const emit = defineEmits<{
  'update:storeId': [storeId: number]
  openStores: []
  'sign-in': []
}>()

const labels = computed(() => analyticsLabels[locale.value])
const storeIdRef = computed(() => props.storeId)
const analyticsQuery = useMerchantAnalyticsQuery(storeIdRef)
const snapshot = computed<MerchantAnalyticsSnapshot | null>(() => analyticsQuery.data.value ?? null)
const errorStatus = computed(() => {
  const error = analyticsQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})
const maxDailyOrders = computed(() => {
  const days = snapshot.value?.trend.days ?? []
  return Math.max(1, ...days.map((day) => Number(day.orderCount)))
})

function money(value: number | null): string {
  return value === null ? labels.value.nullValue : formatMoney(value, locale.value)
}

function handleStoreListAction(): void {
  if (props.storesErrorStatus === 401) emit('sign-in')
  else emit('openStores')
}

function refresh(): void {
  void analyticsQuery.refetch()
}

function barHeight(orderCount: number): string {
  return `${Math.max(3, Math.round((orderCount / maxDailyOrders.value) * 100))}%`
}
</script>

<template>
  <section class="analytics-workbench" data-testid="analytics-workbench">
    <header class="analytics-header">
      <div>
        <p class="analytics-eyebrow">{{ labels.eyebrow }}</p>
        <h1>{{ labels.title }}</h1>
        <p class="analytics-subtitle">{{ labels.subtitle }}</p>
      </div>
    </header>

    <QbStoreSelector
      :stores="stores"
      :store-id="storeId"
      :label="labels.storeLabel"
      :placeholder="labels.storePlaceholder"
      :loading-placeholder="labels.storeLoading"
      :empty-placeholder="labels.storeEmpty"
      :refresh-label="labels.refresh"
      :manage-label="labels.manageStores"
      :loading="storesLoading"
      :refreshing="analyticsQuery.isFetching.value"
      @update:store-id="emit('update:storeId', $event)"
      @refresh="refresh"
      @manage-stores="emit('openStores')"
    />

    <div v-if="storesErrorStatus !== null" class="analytics-state">
      <QbState
        :kind="storesErrorStatus === 401 || storesErrorStatus === 403 ? 'forbidden' : 'error'"
        :title="
          storesErrorStatus === 401 || storesErrorStatus === 403
            ? labels.forbiddenTitle
            : labels.errorTitle
        "
        :description="labels.forbiddenDescription"
        :action-label="storesErrorStatus === 401 ? labels.signIn : labels.manageStores"
        @action="handleStoreListAction"
      />
    </div>

    <div v-else-if="storeId === null && !storesLoading" class="analytics-state">
      <QbState
        kind="empty"
        :title="labels.chooseStoreTitle"
        :description="labels.chooseStoreDescription"
      />
    </div>

    <QbLoadingPanel
      v-else-if="storesLoading || analyticsQuery.isPending.value"
      :message="labels.loading"
    />

    <div v-else-if="errorStatus === 401 || errorStatus === 403" class="analytics-state">
      <QbState
        kind="forbidden"
        :title="labels.forbiddenTitle"
        :description="labels.forbiddenDescription"
        :action-label="errorStatus === 401 ? labels.signIn : undefined"
        @action="emit('sign-in')"
      />
    </div>

    <div v-else-if="analyticsQuery.isError.value || !snapshot" class="analytics-state">
      <QbState
        kind="error"
        :title="labels.errorTitle"
        :description="labels.errorDescription"
        :action-label="labels.retry"
        @action="refresh"
      />
    </div>

    <div v-else class="analytics-content" data-testid="analytics-content">
      <section class="analytics-card qb-card" aria-labelledby="analytics-summary-heading">
        <header class="analytics-card__header">
          <h2 id="analytics-summary-heading">{{ labels.summaryTitle }}</h2>
          <span class="analytics-muted">{{ labels.asOfDate }}: {{ snapshot.asOfDate }}</span>
        </header>
        <div class="analytics-kpis">
          <div class="analytics-kpi">
            <span class="analytics-muted">{{ labels.paidOrders }}</span>
            <strong data-testid="kpi-paid-orders">{{ snapshot.sales.paidOrderCount }}</strong>
          </div>
          <div class="analytics-kpi">
            <span class="analytics-muted">{{ labels.revenue }}</span>
            <strong data-testid="kpi-revenue">{{ money(snapshot.sales.revenue) }}</strong>
          </div>
          <div class="analytics-kpi">
            <span class="analytics-muted">{{ labels.averageOrderValue }}</span>
            <strong data-testid="kpi-average">{{ money(snapshot.sales.averageOrderValue) }}</strong>
          </div>
        </div>
      </section>

      <section class="analytics-card qb-card">
        <header class="analytics-card__header">
          <div>
            <h2>{{ labels.trendTitle }}</h2>
            <p class="analytics-muted">{{ labels.trendSubtitle }}</p>
          </div>
        </header>
        <div class="analytics-trend-stats">
          <div>
            <span class="analytics-muted">{{ labels.completedDeliveries }}:</span>
            <strong>{{ snapshot.trend.completedDeliveryCount }}</strong>
          </div>
          <div>
            <span class="analytics-muted">{{ labels.averageDeliveryMinutes }}:</span>
            <strong>
              {{
                snapshot.trend.averageDeliveryMinutes === null
                  ? labels.nullValue
                  : `${snapshot.trend.averageDeliveryMinutes.toFixed(1)} ${labels.minutesUnit}`
              }}
            </strong>
          </div>
        </div>
        <div class="analytics-bars" role="list" :aria-label="labels.trendTitle">
          <div
            v-for="day in snapshot.trend.days"
            :key="day.date"
            class="analytics-bar-col"
            role="listitem"
            data-testid="trend-bar"
            :title="`${day.date}: ${day.orderCount}`"
          >
            <div class="analytics-bar-track">
              <div class="analytics-bar-fill" :style="{ height: barHeight(day.orderCount) }"></div>
            </div>
          </div>
        </div>
      </section>

      <div class="analytics-grid">
        <section class="analytics-card qb-card">
          <h2>{{ labels.customerSalesTitle }}</h2>
          <table class="qb-table">
            <thead>
              <tr>
                <th>{{ labels.customer }}</th>
                <th>{{ labels.orders }}</th>
                <th>{{ labels.revenue }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in snapshot.customerSales" :key="row.userId">
                <td>{{ row.customerName }}</td>
                <td>{{ row.orderCount }}</td>
                <td>{{ money(row.revenue) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-if="snapshot.customerSales.length === 0" class="analytics-empty">
            {{ labels.noRows }}
          </p>
        </section>

        <section class="analytics-card qb-card">
          <h2>{{ labels.itemRevenueTitle }}</h2>
          <table class="qb-table">
            <thead>
              <tr>
                <th>{{ labels.item }}</th>
                <th>{{ labels.unitsSold }}</th>
                <th>{{ labels.revenue }}</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="(row, index) in snapshot.itemRevenue"
                :key="`${row.itemId ?? 'deleted'}-${index}`"
              >
                <td>{{ row.itemName }}</td>
                <td>{{ row.unitsSold }}</td>
                <td>{{ money(row.revenue) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-if="snapshot.itemRevenue.length === 0" class="analytics-empty">
            {{ labels.noRows }}
          </p>
        </section>

        <section class="analytics-card qb-card">
          <h2>{{ labels.unsoldTitle }}</h2>
          <ul class="analytics-list">
            <li v-for="item in snapshot.unsoldItems" :key="item.itemId">
              <strong>{{ item.itemName }}</strong>
              <span class="analytics-muted">{{ item.categoryName }}</span>
            </li>
          </ul>
          <p v-if="snapshot.unsoldItems.length === 0" class="analytics-empty">
            {{ labels.noRows }}
          </p>
        </section>

        <section class="analytics-card qb-card">
          <h2>{{ labels.categoryHierarchyTitle }}</h2>
          <ul class="analytics-list">
            <li v-for="category in snapshot.categoryHierarchy" :key="category.categoryId">
              <strong>{{ category.categoryName }}</strong>
              <span class="analytics-muted">
                {{ category.parentName ?? labels.topLevel }}
              </span>
            </li>
          </ul>
          <p v-if="snapshot.categoryHierarchy.length === 0" class="analytics-empty">
            {{ labels.noRows }}
          </p>
        </section>

        <section class="analytics-card qb-card">
          <h2>{{ labels.storeAverageTitle }}</h2>
          <table class="qb-table">
            <thead>
              <tr>
                <th>{{ labels.item }}</th>
                <th>{{ labels.category }}</th>
                <th>{{ labels.price }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in snapshot.aboveStoreAverageItems" :key="item.itemId">
                <td>{{ item.itemName }}</td>
                <td>{{ item.categoryName }}</td>
                <td>{{ money(item.price) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-if="snapshot.aboveStoreAverageItems.length === 0" class="analytics-empty">
            {{ labels.noRows }}
          </p>
        </section>

        <section class="analytics-card qb-card">
          <h2>{{ labels.categoryPremiumTitle }}</h2>
          <table class="qb-table">
            <thead>
              <tr>
                <th>{{ labels.item }}</th>
                <th>{{ labels.category }}</th>
                <th>{{ labels.price }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in snapshot.categoryPremiumItems" :key="item.itemId">
                <td>{{ item.itemName }}</td>
                <td>{{ item.categoryName }}</td>
                <td>{{ money(item.price) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-if="snapshot.categoryPremiumItems.length === 0" class="analytics-empty">
            {{ labels.noRows }}
          </p>
        </section>
      </div>

      <section class="analytics-card qb-card">
        <h2>{{ labels.audiencesTitle }}</h2>
        <div class="analytics-audience-grid">
          <div class="analytics-audience-box">
            <div class="analytics-audience-head">
              <h3>{{ labels.reachTitle }}</h3>
              <QbBadge tone="info">{{ snapshot.audiences.orderedOrReviewed.length }}</QbBadge>
            </div>
            <p v-if="snapshot.audiences.orderedOrReviewed.length === 0" class="analytics-empty">
              {{ labels.noRows }}
            </p>
            <ul v-else class="analytics-chips">
              <li v-for="person in snapshot.audiences.orderedOrReviewed" :key="person.userId">
                {{ person.customerName }}
              </li>
            </ul>
          </div>
          <div class="analytics-audience-box">
            <div class="analytics-audience-head">
              <h3>{{ labels.reviewedTitle }}</h3>
              <QbBadge tone="success">{{ snapshot.audiences.orderedAndReviewed.length }}</QbBadge>
            </div>
            <p v-if="snapshot.audiences.orderedAndReviewed.length === 0" class="analytics-empty">
              {{ labels.noRows }}
            </p>
            <ul v-else class="analytics-chips">
              <li v-for="person in snapshot.audiences.orderedAndReviewed" :key="person.userId">
                {{ person.customerName }}
              </li>
            </ul>
          </div>
          <div class="analytics-audience-box">
            <div class="analytics-audience-head">
              <h3>{{ labels.awaitingReviewTitle }}</h3>
              <QbBadge tone="warning">{{ snapshot.audiences.orderedNotReviewed.length }}</QbBadge>
            </div>
            <p v-if="snapshot.audiences.orderedNotReviewed.length === 0" class="analytics-empty">
              {{ labels.noRows }}
            </p>
            <ul v-else class="analytics-chips">
              <li v-for="person in snapshot.audiences.orderedNotReviewed" :key="person.userId">
                {{ person.customerName }}
              </li>
            </ul>
          </div>
          <div class="analytics-audience-box" data-testid="full-coverage-box">
            <div class="analytics-audience-head">
              <h3>{{ labels.fullCoverageTitle }}</h3>
              <QbBadge tone="neutral">{{ snapshot.fullCoverageCustomers.length }}</QbBadge>
            </div>
            <p v-if="snapshot.fullCoverageCustomers.length === 0" class="analytics-empty">
              {{ labels.noRows }}
            </p>
            <ul v-else class="analytics-chips">
              <li v-for="person in snapshot.fullCoverageCustomers" :key="person.userId">
                {{ person.customerName }}
              </li>
            </ul>
          </div>
        </div>
      </section>

      <section class="analytics-card qb-card">
        <h2>{{ labels.fulfillmentTitle }}</h2>
        <div class="analytics-table-scroll">
          <table class="qb-table">
            <thead>
              <tr>
                <th>{{ labels.orderId }}</th>
                <th>{{ labels.customer }}</th>
                <th>{{ labels.status }}</th>
                <th>{{ labels.amount }}</th>
                <th>{{ labels.paymentMethod }}</th>
                <th>{{ labels.courier }}</th>
                <th>{{ labels.rating }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="order in snapshot.fulfillmentOrders" :key="order.orderId">
                <td>#{{ order.orderId }}</td>
                <td>{{ order.customerName }}</td>
                <td>
                  <QbBadge :tone="orderStatusTone(order.status)">{{
                    orderStatusLabel(order.status, locale)
                  }}</QbBadge>
                </td>
                <td>{{ money(order.totalAmount) }}</td>
                <td>{{ order.paymentMethod ?? labels.nullValue }}</td>
                <td>{{ order.courierName ?? labels.nullValue }}</td>
                <td>{{ order.rating ?? labels.nullValue }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-if="snapshot.fulfillmentOrders.length === 0" class="analytics-empty">
          {{ labels.noRows }}
        </p>
      </section>
    </div>
  </section>
</template>

<style scoped>
.analytics-workbench {
  display: flex;
  flex-direction: column;
  gap: 1.25rem;
}

.analytics-header h1 {
  margin: 0.2rem 0 0.5rem;
}

.analytics-eyebrow {
  margin: 0;
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--ui-muted-foreground, #64748b);
}

.analytics-subtitle,
.analytics-muted,
.analytics-empty {
  margin: 0.25rem 0 0;
  color: #64748b;
  font-size: 0.9rem;
}

.analytics-content {
  display: flex;
  flex-direction: column;
  gap: 1.25rem;
}

.analytics-card {
  min-width: 0;
  padding: 1.25rem;
}

.analytics-card h2 {
  margin: 0 0 0.85rem;
  font-size: 1.05rem;
}

.analytics-card__header {
  display: flex;
  justify-content: space-between;
  gap: 1rem;
  flex-wrap: wrap;
}

.analytics-kpis {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 1rem;
}

.analytics-kpi {
  display: flex;
  flex-direction: column;
  gap: 0.4rem;
  padding: 1rem;
  border-radius: 0.75rem;
  background: #f8fafc;
}

.analytics-kpi strong {
  font-size: 1.6rem;
}

.analytics-trend-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 2rem;
  margin-bottom: 1rem;
}

.analytics-trend-stats > div {
  display: inline-flex;
  gap: 0.4rem;
}

.analytics-bars {
  display: flex;
  align-items: flex-end;
  gap: 4px;
  height: 110px;
  padding-top: 0.5rem;
}

.analytics-bar-col {
  flex: 1;
  height: 100%;
  display: flex;
  align-items: flex-end;
}

.analytics-bar-track {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: flex-end;
  background: #f1f5f9;
  border-radius: 3px;
}

.analytics-bar-fill {
  width: 100%;
  min-height: 2px;
  background: #245a7a;
  border-radius: 3px;
}

.analytics-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(340px, 1fr));
  gap: 1.25rem;
}

.analytics-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.55rem;
}

.analytics-list li {
  display: flex;
  justify-content: space-between;
  gap: 0.75rem;
  padding-bottom: 0.5rem;
  border-bottom: 1px solid #e2e8f0;
}

.analytics-audience-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
  gap: 1rem;
}

.analytics-audience-box {
  padding: 1rem;
  border: 1px solid #e2e8f0;
  border-radius: 0.75rem;
}

.analytics-audience-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 0.75rem;
  margin-bottom: 0.75rem;
}

.analytics-audience-head h3 {
  margin: 0;
  font-size: 0.95rem;
}

.analytics-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem;
  list-style: none;
  margin: 0;
  padding: 0;
}

.analytics-chips li {
  padding: 0.3rem 0.65rem;
  border-radius: 999px;
  background: #f1f5f9;
  font-size: 0.82rem;
}

.analytics-table-scroll {
  overflow-x: auto;
}

.analytics-state {
  display: flex;
  justify-content: center;
}
</style>
