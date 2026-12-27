<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import type { CourierOrder, DeliveryPoolItem, VehicleType } from '@/shared/api/generated/models'
import { VehicleType as VEHICLE_TYPE } from '@/shared/api/generated/models/vehicleType'
import { orderStatusLabel, orderStatusTone } from '@/shared/domain/orderStatus'
import { formatDateTime, formatMoney } from '@/shared/format'
import { locale } from '@/shared/i18n'
import {
  createSnapshotSse,
  type SnapshotSseController,
  type SseConnectionStatus,
} from '@/shared/realtime'
import { QbBadge, QbLoadingPanel, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldDescription, FieldLabel } from '@ui-sdk/vue/field'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectItemIndicator,
  SelectTrigger,
  SelectValue,
} from '@ui-sdk/vue/select'
import { Switch, SwitchThumb } from '@ui-sdk/vue/switch'
import { Tabs, TabsIndicator, TabsList, TabsPanel, TabsTab } from '@ui-sdk/vue/tabs'
import { useQueryClient } from '@tanstack/vue-query'
import {
  Check,
  ChevronDown,
  CircleCheck,
  ClipboardList,
  Clock,
  LoaderCircle,
  MapPin,
  Package,
  RefreshCw,
  Store,
  Truck,
  Wifi,
  WifiOff,
} from '@lucide/vue'
import { computed, onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import {
  claimDeliveryCommand,
  deliverDeliveryCommand,
  pickupDeliveryCommand,
  updateCourierProfileCommand,
} from '../commands'
import { courierLabels } from '../labels'
import {
  refreshCourierSnapshots,
  useCourierOrdersQuery,
  useCourierProfileQuery,
  useDeliveryPoolQuery,
} from '../queries'

type DeliveryAction = 'claim' | 'pickup' | 'deliver'

const emit = defineEmits<{ 'sign-in': [] }>()

const labels = computed(() => courierLabels[locale.value])
const queryClient = useQueryClient()
const profileQuery = useCourierProfileQuery()
const poolQuery = useDeliveryPoolQuery()
const ordersQuery = useCourierOrdersQuery()

const controller = shallowRef<SnapshotSseController | null>(null)
const connection = computed<SseConnectionStatus>(() => controller.value?.connection.value ?? 'idle')
const realtimeReady = computed(() => controller.value?.ready.value ?? false)

const availability = ref(false)
const vehicleType = ref<VehicleType>(VEHICLE_TYPE.EBIKE)
const profileBusy = ref(false)
const busyAction = ref<string | null>(null)
const feedback = ref<{ tone: 'success' | 'danger'; message: string } | null>(null)
const activeTab = ref<'pool' | 'active' | 'completed'>('pool')

const profile = computed(() => profileQuery.data.value ?? null)
const pool = computed(() => poolQuery.data.value ?? [])
const orders = computed(() => ordersQuery.data.value ?? [])
const activeOrders = computed(() => orders.value.filter((order) => order.deliveredAt === null))
const completedOrders = computed(() => orders.value.filter((order) => order.deliveredAt !== null))
const hasActiveOrders = computed(
  () => (profile.value?.activeOrderCount ?? activeOrders.value.length) > 0,
)

const vehicleItems = computed(() => [
  { value: VEHICLE_TYPE.BICYCLE, label: labels.value.vehicleBicycle },
  { value: VEHICLE_TYPE.EBIKE, label: labels.value.vehicleEbike },
  { value: VEHICLE_TYPE.MOTORCYCLE, label: labels.value.vehicleMotorcycle },
])

const connectionLabel = computed(() => {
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
  if (connection.value === 'connecting' || connection.value === 'reconnecting') return 'warning'
  return 'danger'
})

const loading = computed(
  () =>
    profileQuery.isPending.value ||
    poolQuery.isPending.value ||
    ordersQuery.isPending.value ||
    (!realtimeReady.value && connection.value === 'connecting'),
)

const firstError = computed(
  () => profileQuery.error.value ?? poolQuery.error.value ?? ordersQuery.error.value,
)
const errorStatus = computed(() =>
  firstError.value instanceof ApiRequestError ? firstError.value.status : null,
)

watch(
  profile,
  (next) => {
    if (!next) return
    availability.value = next.isAvailable
    vehicleType.value = next.vehicleType
  },
  { immediate: true },
)

function startRealtime(): void {
  controller.value?.stop()
  const next = createSnapshotSse({
    url: '/api/couriers/me/delivery-pool/event',
    events: ['delivery-pool'],
    debounceMs: 150,
    snapshot: async ({ signal }) => {
      await refreshCourierSnapshots(queryClient, signal)
    },
  })
  controller.value = next
  void next.start()
}

function stopRealtime(): void {
  controller.value?.stop()
  controller.value = null
}

startRealtime()
onBeforeUnmount(stopRealtime)

async function refreshAll(): Promise<void> {
  feedback.value = null
  try {
    await refreshCourierSnapshots(queryClient)
  } catch {
    feedback.value = { tone: 'danger', message: labels.value.actionFailed }
  }
}

async function saveVehicle(
  next: VehicleType | null,
  details: { cancel: () => void },
): Promise<void> {
  details.cancel()
  if (!next || profileBusy.value) return
  feedback.value = null
  profileBusy.value = true
  try {
    await updateCourierProfileCommand(queryClient, next)
    feedback.value = { tone: 'success', message: labels.value.profileSaved }
  } catch (error) {
    feedback.value = {
      tone: 'danger',
      message:
        error instanceof ApiRequestError && error.status === 409
          ? labels.value.profileConflict
          : labels.value.profileFailed,
    }
  } finally {
    profileBusy.value = false
  }
}

async function saveAvailability(next: boolean, details: { cancel: () => void }): Promise<void> {
  details.cancel()
  if (profileBusy.value) return
  feedback.value = null
  profileBusy.value = true
  try {
    await updateCourierProfileCommand(queryClient, undefined, next)
    availability.value = next
    feedback.value = { tone: 'success', message: labels.value.profileSaved }
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 409) {
      feedback.value = { tone: 'danger', message: labels.value.profileConflict }
    } else {
      feedback.value = { tone: 'danger', message: labels.value.profileFailed }
    }
  } finally {
    profileBusy.value = false
  }
}

async function handleClaim(item: DeliveryPoolItem): Promise<void> {
  if (!availability.value) return
  await runDeliveryAction('claim', item.orderId)
}

async function handlePickup(order: CourierOrder): Promise<void> {
  await runDeliveryAction('pickup', order.orderId)
}

async function handleDeliver(order: CourierOrder): Promise<void> {
  await runDeliveryAction('deliver', order.orderId)
}

async function runDeliveryAction(action: DeliveryAction, orderId: number): Promise<void> {
  if (busyAction.value !== null) return
  feedback.value = null
  busyAction.value = `${action}:${orderId}`
  try {
    if (action === 'claim') {
      await claimDeliveryCommand(queryClient, orderId)
      activeTab.value = 'active'
    } else if (action === 'pickup') {
      await pickupDeliveryCommand(queryClient, orderId)
    } else {
      await deliverDeliveryCommand(queryClient, orderId)
      activeTab.value = 'completed'
    }
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      emit('sign-in')
      return
    }

    const conflict = error instanceof ApiRequestError && error.status === 409
    feedback.value = {
      tone: 'danger',
      message:
        action === 'claim' && conflict
          ? labels.value.claimConflict
          : conflict
            ? labels.value.actionConflict
            : labels.value.actionFailed,
    }
    if (conflict) {
      await refreshCourierSnapshots(queryClient).catch(() => undefined)
    }
  } finally {
    busyAction.value = null
  }
}

function isBusy(action: DeliveryAction, orderId: number): boolean {
  return busyAction.value === `${action}:${orderId}`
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
      <div class="qb-workbench__actions">
        <QbBadge :tone="connectionTone">
          <Wifi v-if="connection === 'open'" :size="13" aria-hidden="true" />
          <WifiOff v-else :size="13" aria-hidden="true" />
          {{ connectionLabel }}
        </QbBadge>
        <Button type="button" class="qb-button" :disabled="loading" @click="refreshAll">
          <RefreshCw
            :size="16"
            :class="loading ? 'animate-spin motion-reduce:animate-none' : ''"
            aria-hidden="true"
          />
          <span>{{ labels.refresh }}</span>
        </Button>
      </div>
    </header>

    <QbLoadingPanel v-if="loading" :message="labels.loading" />

    <div v-else-if="errorStatus === 401 || errorStatus === 403" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.forbiddenTitle"
        :description="labels.forbiddenDescription"
        :action-label="labels.signIn"
        @action="emit('sign-in')"
      />
    </div>

    <div v-else-if="firstError" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.loadFailedTitle"
        :description="labels.loadFailedDescription"
        :action-label="labels.retry"
        @action="refreshAll"
      />
    </div>

    <template v-else>
      <section class="qb-courier-controls qb-card">
        <Field name="courier-vehicle">
          <FieldLabel>{{ labels.vehicle }}</FieldLabel>
          <Select
            :value="vehicleType"
            :items="vehicleItems"
            :disabled="profileBusy"
            @value-change="saveVehicle"
          >
            <SelectTrigger class="qb-select-trigger">
              <SelectValue />
              <ChevronDown :size="16" aria-hidden="true" />
            </SelectTrigger>
            <SelectContent class="qb-select-content">
              <SelectItem v-for="option in vehicleItems" :key="option.value" :value="option.value">
                {{ option.label }}
                <SelectItemIndicator>
                  <Check :size="14" aria-hidden="true" />
                </SelectItemIndicator>
              </SelectItem>
            </SelectContent>
          </Select>
          <FieldDescription>{{ labels.vehicleDescription }}</FieldDescription>
        </Field>

        <Field name="courier-availability" class="qb-courier-availability">
          <div class="qb-courier-availability__copy">
            <FieldLabel>
              {{ labels.availability }}
              <QbBadge :tone="availability ? 'success' : 'neutral'">
                {{ availability ? labels.availabilityOn : labels.availabilityOff }}
              </QbBadge>
            </FieldLabel>
            <FieldDescription>
              {{ hasActiveOrders ? labels.restBlocked : labels.availabilityHint }}
            </FieldDescription>
          </div>
          <Switch
            :checked="availability"
            :disabled="profileBusy || hasActiveOrders"
            @checked-change="saveAvailability"
          >
            <SwitchThumb />
          </Switch>
        </Field>

        <div class="qb-courier-stat">
          <span>{{ labels.activeCount }}</span>
          <strong>{{ profile?.activeOrderCount ?? activeOrders.length }}</strong>
        </div>
      </section>

      <p
        v-if="feedback"
        class="qb-alert"
        :class="feedback.tone === 'success' ? 'qb-alert--success' : 'qb-alert--danger'"
        :role="feedback.tone === 'success' ? 'status' : 'alert'"
      >
        {{ feedback.message }}
      </p>

      <Tabs v-model:value="activeTab">
        <TabsList class="qb-tabs-list qb-tabs-list--scroll">
          <TabsTab value="pool">
            {{ labels.poolTab }}
            <span class="qb-tab-count">{{ pool.length }}</span>
          </TabsTab>
          <TabsTab value="active">
            {{ labels.activeTab }}
            <span class="qb-tab-count">{{ activeOrders.length }}</span>
          </TabsTab>
          <TabsTab value="completed">
            {{ labels.completedTab }}
            <span class="qb-tab-count">{{ completedOrders.length }}</span>
          </TabsTab>
          <TabsIndicator class="qb-tabs-indicator" />
        </TabsList>

        <TabsPanel value="pool">
          <div v-if="!availability" class="qb-inline-state">
            <QbState
              kind="empty"
              :title="labels.poolOfflineTitle"
              :description="labels.poolOfflineDescription"
            />
          </div>
          <div v-else-if="pool.length === 0" class="qb-inline-state">
            <QbState
              kind="empty"
              :title="labels.poolEmptyTitle"
              :description="labels.poolEmptyDescription"
            />
          </div>
          <div v-else class="qb-delivery-grid">
            <article v-for="item in pool" :key="item.orderId" class="qb-card qb-delivery-card">
              <header class="qb-delivery-card__header">
                <div>
                  <p class="qb-delivery-card__id">#{{ item.orderId }}</p>
                  <p class="qb-delivery-card__store">
                    <Store :size="14" aria-hidden="true" />
                    {{ item.storeName }}
                  </p>
                </div>
                <strong>{{ formatMoney(item.totalAmount, locale) }}</strong>
              </header>

              <dl class="qb-delivery-route">
                <div>
                  <dt>{{ labels.pickupAddress }}</dt>
                  <dd>{{ item.storeAddress }}</dd>
                </div>
                <div class="qb-delivery-route__connector" aria-hidden="true" />
                <div>
                  <dt>{{ labels.deliveryAddress }}</dt>
                  <dd>
                    <MapPin :size="14" aria-hidden="true" />
                    {{ item.deliveryAddress }}
                  </dd>
                </div>
              </dl>

              <footer class="qb-delivery-card__footer">
                <span class="qb-delivery-card__time">
                  <Clock :size="14" aria-hidden="true" />
                  {{ formatDateTime(item.createdAt, locale) }}
                </span>
                <Button
                  type="button"
                  class="qb-button qb-button--primary"
                  data-variant="solid"
                  :disabled="busyAction !== null || !availability"
                  @click="() => handleClaim(item)"
                >
                  <LoaderCircle
                    v-if="isBusy('claim', item.orderId)"
                    :size="16"
                    class="animate-spin motion-reduce:animate-none"
                    aria-hidden="true"
                  />
                  <Truck v-else :size="16" aria-hidden="true" />
                  <span>{{ isBusy('claim', item.orderId) ? labels.claiming : labels.claim }}</span>
                </Button>
              </footer>
            </article>
          </div>
        </TabsPanel>

        <TabsPanel value="active">
          <div v-if="activeOrders.length === 0" class="qb-inline-state">
            <QbState
              kind="empty"
              :title="labels.activeEmptyTitle"
              :description="labels.activeEmptyDescription"
            />
          </div>
          <div v-else class="qb-delivery-grid">
            <article
              v-for="order in activeOrders"
              :key="order.orderId"
              class="qb-card qb-delivery-card"
            >
              <header class="qb-delivery-card__header">
                <div>
                  <p class="qb-delivery-card__id">#{{ order.orderId }}</p>
                  <p class="qb-delivery-card__store">
                    <Store :size="14" aria-hidden="true" />
                    {{ order.storeName }}
                  </p>
                </div>
                <QbBadge :tone="orderStatusTone(order.status)">
                  {{ orderStatusLabel(order.status, locale) }}
                </QbBadge>
              </header>

              <dl class="qb-delivery-route">
                <div>
                  <dt>{{ labels.pickupAddress }}</dt>
                  <dd>{{ order.storeAddress }}</dd>
                </div>
                <div class="qb-delivery-route__connector" aria-hidden="true" />
                <div>
                  <dt>{{ labels.deliveryAddress }}</dt>
                  <dd>
                    <MapPin :size="14" aria-hidden="true" />
                    {{ order.deliveryAddress }}
                  </dd>
                </div>
              </dl>

              <dl class="qb-delivery-meta">
                <div>
                  <dt>{{ labels.remark }}</dt>
                  <dd>{{ order.remark || labels.noRemark }}</dd>
                </div>
                <div>
                  <dt>{{ labels.pickupAt }}</dt>
                  <dd>{{ formatDateTime(order.pickedUpAt, locale) }}</dd>
                </div>
                <div>
                  <dt>{{ labels.orderTotal }}</dt>
                  <dd>{{ formatMoney(order.totalAmount, locale) }}</dd>
                </div>
              </dl>

              <footer class="qb-delivery-card__footer">
                <span class="qb-delivery-card__time">
                  <ClipboardList :size="14" aria-hidden="true" />
                  {{ order.storeName }}
                </span>

                <Button
                  v-if="order.status === 'READY'"
                  type="button"
                  class="qb-button qb-button--primary"
                  data-variant="solid"
                  :disabled="busyAction !== null"
                  @click="() => handlePickup(order)"
                >
                  <LoaderCircle
                    v-if="isBusy('pickup', order.orderId)"
                    :size="16"
                    class="animate-spin motion-reduce:animate-none"
                    aria-hidden="true"
                  />
                  <Package v-else :size="16" aria-hidden="true" />
                  <span>
                    {{ isBusy('pickup', order.orderId) ? labels.pickingUp : labels.pickup }}
                  </span>
                </Button>

                <Button
                  v-else-if="order.status === 'DELIVERING'"
                  type="button"
                  class="qb-button qb-button--primary"
                  data-variant="solid"
                  :disabled="busyAction !== null"
                  @click="() => handleDeliver(order)"
                >
                  <LoaderCircle
                    v-if="isBusy('deliver', order.orderId)"
                    :size="16"
                    class="animate-spin motion-reduce:animate-none"
                    aria-hidden="true"
                  />
                  <CircleCheck v-else :size="16" aria-hidden="true" />
                  <span>
                    {{ isBusy('deliver', order.orderId) ? labels.delivering : labels.deliver }}
                  </span>
                </Button>
              </footer>
            </article>
          </div>
        </TabsPanel>

        <TabsPanel value="completed">
          <div v-if="completedOrders.length === 0" class="qb-inline-state">
            <QbState
              kind="empty"
              :title="labels.completedEmptyTitle"
              :description="labels.completedEmptyDescription"
            />
          </div>
          <div v-else class="qb-delivery-grid">
            <article
              v-for="order in completedOrders"
              :key="order.orderId"
              class="qb-card qb-delivery-card"
            >
              <header class="qb-delivery-card__header">
                <div>
                  <p class="qb-delivery-card__id">#{{ order.orderId }}</p>
                  <p class="qb-delivery-card__store">
                    <Store :size="14" aria-hidden="true" />
                    {{ order.storeName }}
                  </p>
                </div>
                <QbBadge :tone="orderStatusTone(order.status)">
                  {{ orderStatusLabel(order.status, locale) }}
                </QbBadge>
              </header>
              <dl class="qb-delivery-meta">
                <div>
                  <dt>{{ labels.deliveryAddress }}</dt>
                  <dd>{{ order.deliveryAddress }}</dd>
                </div>
                <div>
                  <dt>{{ labels.deliverAt }}</dt>
                  <dd>{{ formatDateTime(order.deliveredAt, locale) }}</dd>
                </div>
                <div>
                  <dt>{{ labels.orderTotal }}</dt>
                  <dd>{{ formatMoney(order.totalAmount, locale) }}</dd>
                </div>
              </dl>
            </article>
          </div>
        </TabsPanel>
      </Tabs>
    </template>
  </section>
</template>

<style scoped>
.qb-workbench__heading {
  align-items: flex-start;
}

.qb-workbench__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 0.5rem;
}

.qb-courier-controls {
  display: grid;
  grid-template-columns: minmax(12rem, 1fr) minmax(15rem, 1.5fr) auto;
  align-items: center;
  gap: 1.25rem;
  margin-block: 1.5rem;
}

.qb-courier-availability {
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  padding-inline: 1.25rem;
  border-inline: 1px solid var(--ui-border);
}

.qb-courier-availability__copy {
  min-width: 0;
}

.qb-courier-stat {
  display: grid;
  gap: 0.15rem;
  text-align: right;
}

.qb-courier-stat span {
  color: #65786e;
  font-size: 0.72rem;
  font-weight: 700;
  text-transform: uppercase;
}

.qb-courier-stat strong {
  font-size: 1.6rem;
}

.qb-tab-count {
  display: inline-grid;
  place-items: center;
  min-width: 1.35rem;
  height: 1.35rem;
  padding-inline: 0.3rem;
  margin-left: 0.35rem;
  border-radius: 999px;
  background: #e7ede9;
  color: #35483f;
  font-size: 0.68rem;
  font-weight: 700;
}

.qb-delivery-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 22rem), 1fr));
  gap: 1rem;
  padding-top: 1rem;
}

.qb-delivery-card {
  display: flex;
  flex-direction: column;
  gap: 1rem;
  min-width: 0;
}

.qb-delivery-card__header,
.qb-delivery-card__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}

.qb-delivery-card__id {
  margin: 0;
  font-size: 1.05rem;
  font-weight: 700;
}

.qb-delivery-card__store,
.qb-delivery-card__time,
.qb-delivery-route dd,
.qb-delivery-meta dd {
  display: flex;
  align-items: flex-start;
  gap: 0.35rem;
}

.qb-delivery-card__store {
  align-items: center;
  margin: 0.25rem 0 0;
  color: #52675c;
  font-size: 0.8rem;
}

.qb-delivery-route {
  display: grid;
  gap: 0.55rem;
  margin: 0;
}

.qb-delivery-route__connector {
  width: 2px;
  height: 0.85rem;
  margin-left: 0.28rem;
  background: #c8d5cc;
}

.qb-delivery-route dt,
.qb-delivery-meta dt {
  color: #65786e;
  font-size: 0.7rem;
  font-weight: 700;
  text-transform: uppercase;
}

.qb-delivery-route dd,
.qb-delivery-meta dd {
  margin: 0.22rem 0 0;
  font-size: 0.84rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.qb-delivery-meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.75rem;
  padding-top: 0.85rem;
  margin: 0;
  border-top: 1px solid var(--ui-border);
}

.qb-delivery-card__footer {
  padding-top: 0.85rem;
  margin-top: auto;
  border-top: 1px solid var(--ui-border);
}

.qb-delivery-card__time {
  align-items: center;
  color: #65786e;
  font-size: 0.75rem;
}

@media (max-width: 767px) {
  .qb-courier-controls {
    grid-template-columns: 1fr;
  }

  .qb-courier-availability {
    padding-block: 1rem;
    padding-inline: 0;
    border-block: 1px solid var(--ui-border);
    border-inline: 0;
  }

  .qb-courier-stat {
    text-align: left;
  }
}

@media (max-width: 519px) {
  .qb-delivery-card__footer {
    align-items: stretch;
    flex-direction: column;
  }

  .qb-delivery-meta {
    grid-template-columns: 1fr;
  }
}
</style>
