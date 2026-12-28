<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import type {
  MerchantOrder,
  MerchantOrderFilterStatus,
  MerchantStore,
} from '@/shared/api/generated/models'
import { MerchantOrderFilterStatus as FILTER_STATUS } from '@/shared/api/generated/models/merchantOrderFilterStatus'
import { fulfillmentProgress, orderStatusLabel, orderStatusTone } from '@/shared/domain/orderStatus'
import { formatDateTime, formatMoney } from '@/shared/format'
import { locale } from '@/shared/i18n'
import {
  createSnapshotSse,
  type SnapshotSseController,
  type SseConnectionStatus,
} from '@/shared/realtime'
import { QbBadge, QbLoadingPanel, QbState, QbStoreSelector } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Tabs, TabsIndicator, TabsList, TabsPanel, TabsTab } from '@ui-sdk/vue/tabs'
import { useQueryClient } from '@tanstack/vue-query'
import {
  ChefHat,
  ClipboardList,
  Clock,
  LoaderCircle,
  MapPin,
  PackageCheck,
  Wifi,
  WifiOff,
} from '@lucide/vue'
import { computed, onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { acceptMerchantOrderCommand, readyMerchantOrderCommand } from '../commands'
import { merchantOrderLabels } from '../labels'
import { refreshMerchantOrdersSnapshot, useMerchantOrdersQuery } from '../queries'

type FilterValue = 'ALL' | MerchantOrderFilterStatus
type OrderAction = 'accept' | 'ready'

const props = withDefaults(
  defineProps<{
    stores?: MerchantStore[]
    storesLoading?: boolean
    storesErrorStatus?: number | null
    storeId: number | null
    status: MerchantOrderFilterStatus | null
  }>(),
  {
    stores: () => [],
    storesLoading: false,
    storesErrorStatus: null,
  },
)

const emit = defineEmits<{
  'update:storeId': [storeId: number]
  'update:status': [status: MerchantOrderFilterStatus | null]
  openStores: []
  'sign-in': []
}>()

const labels = computed(() => merchantOrderLabels[locale.value])
const queryClient = useQueryClient()
const actionError = ref('')
const busyAction = ref<string | null>(null)

const storeIdRef = computed(() => props.storeId)
const statusRef = computed(() => props.status)
const ordersQuery = useMerchantOrdersQuery(storeIdRef, statusRef)
const controller = shallowRef<SnapshotSseController | null>(null)

const connection = computed<SseConnectionStatus>(() => controller.value?.connection.value ?? 'idle')
const realtimeReady = computed(() => controller.value?.ready.value ?? false)
const realtimeLastError = computed(() => controller.value?.lastError.value ?? null)

const orders = computed(() => ordersQuery.data.value ?? [])
const filterTabs = computed<Array<{ value: FilterValue; label: string }>>(() => [
  { value: 'ALL', label: labels.value.allStatuses },
  ...Object.values(FILTER_STATUS).map((status) => ({
    value: status,
    label: orderStatusLabel(status, locale.value),
  })),
])

const selectedFilter = computed<FilterValue>(() => props.status ?? 'ALL')

const connectionLabel = computed(() => {
  if (props.storeId === null) return labels.value.closed
  const texts: Record<SseConnectionStatus, string> = {
    idle: labels.value.closed,
    connecting: labels.value.connecting,
    open: labels.value.live,
    reconnecting: labels.value.reconnecting,
    closed: labels.value.closed,
  }
  return texts[connection.value]
})

const connectionTone = computed(() => {
  if (connection.value === 'open') return 'success'
  if (connection.value === 'reconnecting' || connection.value === 'connecting') return 'warning'
  return 'danger'
})

const queryErrorStatus = computed(() => {
  const error = ordersQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})

const showBlockingLoading = computed(
  () =>
    props.storeId !== null &&
    !realtimeReady.value &&
    (ordersQuery.isPending.value || connection.value === 'connecting'),
)

function startRealtime(storeId: number): void {
  controller.value?.stop()
  const next = createSnapshotSse({
    url: `/api/merchant/stores/${storeId}/orders/event`,
    events: ['order-status'],
    debounceMs: 150,
    snapshot: async ({ signal }) => {
      await refreshMerchantOrdersSnapshot(queryClient, storeId, props.status, signal)
    },
  })
  controller.value = next
  void next.start()
}

function stopRealtime(): void {
  controller.value?.stop()
  controller.value = null
}

watch(
  () => props.storeId,
  (storeId) => {
    actionError.value = ''
    stopRealtime()
    if (storeId !== null) startRealtime(storeId)
  },
  { immediate: true },
)

onBeforeUnmount(stopRealtime)

function handleFilterChange(next: string | null): void {
  if (next === 'ALL') {
    emit('update:status', null)
    return
  }
  if (next && Object.values(FILTER_STATUS).includes(next as MerchantOrderFilterStatus)) {
    emit('update:status', next as MerchantOrderFilterStatus)
  }
}

async function retryLoad(): Promise<void> {
  if (props.storeId === null) return
  actionError.value = ''
  await refreshMerchantOrdersSnapshot(queryClient, props.storeId, props.status)
}

function retryRealtime(): void {
  if (props.storeId === null) return
  startRealtime(props.storeId)
}

async function runOrderAction(order: MerchantOrder, action: OrderAction): Promise<void> {
  if (props.storeId === null) return
  const key = `${order.orderId}:${action}`
  if (busyAction.value !== null) return

  actionError.value = ''
  busyAction.value = key
  try {
    if (action === 'accept') {
      await acceptMerchantOrderCommand(queryClient, props.storeId, order.orderId, props.status)
    } else {
      await readyMerchantOrderCommand(queryClient, props.storeId, order.orderId, props.status)
    }
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 409) {
      actionError.value = labels.value.conflict
      await refreshMerchantOrdersSnapshot(queryClient, props.storeId, props.status)
    } else if (error instanceof ApiRequestError && error.status === 401) {
      emit('sign-in')
    } else {
      actionError.value = labels.value.actionFailed
    }
  } finally {
    busyAction.value = null
  }
}

function actionKey(orderId: number, action: OrderAction): string {
  return `${orderId}:${action}`
}

function isBusy(orderId: number, action: OrderAction): boolean {
  return busyAction.value === actionKey(orderId, action)
}
</script>

<template>
  <section class="qb-workbench">
    <header class="qb-page-heading qb-workbench__heading">
      <div>
        <p class="qb-eyebrow">{{ labels.title }}</p>
        <h1 class="qb-page-heading__title">{{ labels.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.subtitle }}</p>
      </div>
      <div class="qb-workbench__live">
        <QbBadge :tone="connectionTone">
          <Wifi v-if="connection === 'open'" :size="13" aria-hidden="true" />
          <WifiOff v-else :size="13" aria-hidden="true" />
          {{ connectionLabel }}
        </QbBadge>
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
      :refreshing="ordersQuery.isFetching.value"
      @update:store-id="emit('update:storeId', $event)"
      @refresh="retryLoad"
      @manage-stores="emit('openStores')"
    />

    <QbState
      v-if="storesErrorStatus === 401"
      kind="forbidden"
      :title="labels.signInRequiredTitle"
      :description="labels.signInRequiredDescription"
      :action-label="labels.signIn"
      @action="emit('sign-in')"
    />

    <QbState
      v-else-if="storesErrorStatus === 403"
      kind="forbidden"
      :title="labels.forbiddenTitle"
      :description="labels.forbiddenDescription"
      :action-label="labels.manageStores"
      @action="emit('openStores')"
    />

    <QbState
      v-else-if="storesErrorStatus !== null"
      kind="error"
      :title="labels.loadFailedTitle"
      :description="labels.loadFailedDescription"
      :action-label="labels.manageStores"
      @action="emit('openStores')"
    />

    <QbState
      v-else-if="storeId === null && !storesLoading"
      kind="empty"
      :title="labels.storeRequiredTitle"
      :description="labels.storeRequiredDescription"
    />

    <template v-else>
      <p v-if="actionError" class="qb-alert qb-alert--danger" role="alert">{{ actionError }}</p>

      <div v-if="queryErrorStatus === 401" class="qb-inline-state">
        <QbState
          kind="forbidden"
          :title="labels.signInRequiredTitle"
          :description="labels.signInRequiredDescription"
          :action-label="labels.signIn"
          @action="emit('sign-in')"
        />
      </div>

      <div v-else-if="queryErrorStatus === 403" class="qb-inline-state">
        <QbState
          kind="forbidden"
          :title="labels.forbiddenTitle"
          :description="labels.forbiddenDescription"
        />
      </div>

      <div v-else-if="ordersQuery.isError.value" class="qb-inline-state">
        <QbState
          kind="error"
          :title="labels.loadFailedTitle"
          :description="labels.loadFailedDescription"
          :action-label="labels.retry"
          @action="retryLoad"
        />
      </div>

      <QbLoadingPanel v-else-if="showBlockingLoading" :message="labels.loading" />

      <div v-else-if="connection === 'closed' && !realtimeReady" class="qb-inline-state">
        <QbState
          kind="error"
          :title="labels.loadFailedTitle"
          :description="realtimeLastError ? labels.loadFailedDescription : labels.closed"
          :action-label="labels.retry"
          @action="retryRealtime"
        />
      </div>

      <template v-else>
        <Tabs :value="selectedFilter" @value-change="handleFilterChange">
          <TabsList class="qb-tabs-list qb-tabs-list--scroll" :aria-label="labels.statusFilter">
            <TabsTab v-for="tab in filterTabs" :key="tab.value" :value="tab.value">
              {{ tab.label }}
            </TabsTab>
            <TabsIndicator class="qb-tabs-indicator" />
          </TabsList>
          <TabsPanel v-for="tab in filterTabs" :key="tab.value" :value="tab.value">
            <div v-if="orders.length === 0" class="qb-inline-state">
              <QbState
                kind="empty"
                :title="labels.emptyTitle"
                :description="labels.emptyDescription"
              />
            </div>

            <div v-else class="qb-order-grid" :aria-live="connection === 'open' ? 'polite' : 'off'">
              <article v-for="order in orders" :key="order.orderId" class="qb-card qb-order-card">
                <header class="qb-order-card__header">
                  <div>
                    <p class="qb-order-card__id">#{{ order.orderId }}</p>
                    <p class="qb-order-card__time">
                      <Clock :size="14" aria-hidden="true" />
                      {{ labels.paidAt }} {{ formatDateTime(order.paidAt, locale) }}
                    </p>
                  </div>
                  <QbBadge :tone="orderStatusTone(order.status)">
                    {{ orderStatusLabel(order.status, locale) }}
                  </QbBadge>
                </header>

                <div class="qb-order-progress" :aria-label="orderStatusLabel(order.status, locale)">
                  <span
                    v-for="step in 5"
                    :key="step"
                    class="qb-order-progress__step"
                    :data-complete="step <= fulfillmentProgress(order.status) ? 'true' : undefined"
                  />
                </div>

                <dl class="qb-order-meta">
                  <div>
                    <dt>{{ labels.customer }}</dt>
                    <dd>{{ order.contactName }} · {{ order.contactPhone }}</dd>
                  </div>
                  <div>
                    <dt>{{ labels.deliveryAddress }}</dt>
                    <dd>
                      <MapPin :size="14" aria-hidden="true" />
                      {{ order.deliveryAddress }}
                    </dd>
                  </div>
                  <div>
                    <dt>{{ labels.remark }}</dt>
                    <dd>{{ order.remark || labels.noRemark }}</dd>
                  </div>
                </dl>

                <div class="qb-order-items">
                  <p class="qb-order-items__title">
                    <ClipboardList :size="15" aria-hidden="true" />
                    {{ labels.items }}
                  </p>
                  <ul>
                    <li v-for="(item, index) in order.items" :key="`${order.orderId}-${index}`">
                      <span>{{ item.quantity }} × {{ item.itemName }}</span>
                      <span>{{ formatMoney(item.quantity * item.unitPrice, locale) }}</span>
                    </li>
                  </ul>
                </div>

                <footer class="qb-order-card__footer">
                  <div>
                    <span class="qb-order-card__total-label">{{ labels.total }}</span>
                    <strong>{{ formatMoney(order.totalAmount, locale) }}</strong>
                  </div>

                  <Button
                    v-if="order.status === 'PAID'"
                    type="button"
                    class="qb-button qb-button--primary"
                    data-variant="solid"
                    :disabled="busyAction !== null"
                    @click="() => runOrderAction(order, 'accept')"
                  >
                    <LoaderCircle
                      v-if="isBusy(order.orderId, 'accept')"
                      :size="16"
                      class="animate-spin motion-reduce:animate-none"
                      aria-hidden="true"
                    />
                    <ChefHat v-else :size="16" aria-hidden="true" />
                    <span>
                      {{ isBusy(order.orderId, 'accept') ? labels.accepting : labels.accept }}
                    </span>
                  </Button>

                  <Button
                    v-else-if="order.status === 'PREPARING'"
                    type="button"
                    class="qb-button qb-button--primary"
                    data-variant="solid"
                    :disabled="busyAction !== null"
                    @click="() => runOrderAction(order, 'ready')"
                  >
                    <LoaderCircle
                      v-if="isBusy(order.orderId, 'ready')"
                      :size="16"
                      class="animate-spin motion-reduce:animate-none"
                      aria-hidden="true"
                    />
                    <PackageCheck v-else :size="16" aria-hidden="true" />
                    <span>
                      {{ isBusy(order.orderId, 'ready') ? labels.markingReady : labels.markReady }}
                    </span>
                  </Button>
                </footer>
              </article>
            </div>
          </TabsPanel>
        </Tabs>
      </template>
    </template>
  </section>
</template>

<style scoped>
.qb-workbench__heading {
  align-items: flex-start;
}

.qb-workbench__live {
  flex: 0 0 auto;
}

.qb-order-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 22rem), 1fr));
  gap: 1rem;
  padding-top: 1rem;
}

.qb-order-card {
  display: flex;
  flex-direction: column;
  gap: 1rem;
  min-width: 0;
}

.qb-order-card__header,
.qb-order-card__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}

.qb-order-card__id {
  margin: 0;
  font-size: 1.1rem;
  font-weight: 700;
}

.qb-order-card__time {
  display: flex;
  align-items: center;
  gap: 0.35rem;
  margin: 0.3rem 0 0;
  color: #65786e;
  font-size: 0.75rem;
}

.qb-order-progress {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 0.25rem;
}

.qb-order-progress__step {
  height: 0.3rem;
  border-radius: 999px;
  background: #dce5df;
}

.qb-order-progress__step[data-complete='true'] {
  background: var(--ui-primary);
}

.qb-order-meta {
  display: grid;
  gap: 0.75rem;
  margin: 0;
}

.qb-order-meta div {
  min-width: 0;
}

.qb-order-meta dt {
  color: #65786e;
  font-size: 0.7rem;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
}

.qb-order-meta dd {
  display: flex;
  align-items: flex-start;
  gap: 0.35rem;
  margin: 0.2rem 0 0;
  font-size: 0.85rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.qb-order-items {
  padding-top: 0.75rem;
  border-top: 1px solid var(--ui-border);
}

.qb-order-items__title {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  margin: 0 0 0.5rem;
  font-size: 0.8rem;
  font-weight: 700;
}

.qb-order-items ul {
  display: grid;
  gap: 0.4rem;
  padding: 0;
  margin: 0;
  list-style: none;
}

.qb-order-items li {
  display: flex;
  justify-content: space-between;
  gap: 1rem;
  color: #35483f;
  font-size: 0.82rem;
}

.qb-order-card__footer {
  padding-top: 0.9rem;
  margin-top: auto;
  border-top: 1px solid var(--ui-border);
}

.qb-order-card__total-label {
  display: block;
  color: #65786e;
  font-size: 0.7rem;
  font-weight: 700;
  text-transform: uppercase;
}

.qb-order-card__footer strong {
  font-size: 1rem;
}

@media (max-width: 639px) {
  .qb-order-card__footer {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
