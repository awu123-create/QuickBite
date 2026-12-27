<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import type { TrackingSnapshot } from '@/shared/api/generated/models'
import {
  FULFILLMENT_STATUS_SEQUENCE,
  fulfillmentProgress,
  orderStatusLabel,
  orderStatusTone,
} from '@/shared/domain/orderStatus'
import { locale } from '@/shared/i18n'
import {
  createSnapshotSse,
  type SnapshotSseController,
  type SseConnectionStatus,
} from '@/shared/realtime'
import { QbBadge, QbLoadingPanel, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { useQueryClient } from '@tanstack/vue-query'
import { CircleCheck, ClipboardList, RefreshCw, Wifi, WifiOff } from '@lucide/vue'
import { computed, onBeforeUnmount, shallowRef, watch } from 'vue'
import { trackingLabels } from '../labels'
import { refreshOrderTrackingSnapshot, useOrderTrackingQuery } from '../queries'
import DeliveryMap from './DeliveryMap.vue'

defineSlots<{
  review?: (props: { snapshot: TrackingSnapshot }) => unknown
}>()

const props = defineProps<{ orderId: number | null }>()
const emit = defineEmits<{ 'sign-in': [] }>()

const labels = computed(() => trackingLabels[locale.value])
const queryClient = useQueryClient()
const orderIdRef = computed(() => props.orderId)
const trackingQuery = useOrderTrackingQuery(orderIdRef)
const controller = shallowRef<SnapshotSseController | null>(null)

const snapshot = computed(() => trackingQuery.data.value ?? null)
const connection = computed<SseConnectionStatus>(() => controller.value?.connection.value ?? 'idle')
const realtimeReady = computed(() => controller.value?.ready.value ?? false)
const lastError = computed(() => controller.value?.lastError.value ?? null)

const loading = computed(
  () =>
    props.orderId !== null &&
    (trackingQuery.isPending.value || (!realtimeReady.value && connection.value === 'connecting')),
)

const errorStatus = computed(() => {
  const error = trackingQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})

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

function startRealtime(orderId: number): void {
  controller.value?.stop()
  const next = createSnapshotSse({
    url: `/api/orders/${orderId}/tracking/event`,
    events: ['order-status'],
    debounceMs: 150,
    snapshot: async ({ signal }) => {
      await refreshOrderTrackingSnapshot(queryClient, orderId, signal)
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
  () => props.orderId,
  (orderId) => {
    stopRealtime()
    if (orderId !== null) startRealtime(orderId)
  },
  { immediate: true },
)

onBeforeUnmount(stopRealtime)

async function retryLoad(): Promise<void> {
  if (props.orderId === null) return
  await refreshOrderTrackingSnapshot(queryClient, props.orderId)
}

function retryRealtime(): void {
  if (props.orderId !== null) startRealtime(props.orderId)
}
</script>

<template>
  <section class="qb-tracking">
    <header class="qb-page-heading qb-tracking__heading">
      <div>
        <p class="qb-eyebrow">{{ labels.title }}</p>
        <h1 class="qb-page-heading__title">{{ labels.order }} #{{ orderId ?? '-' }}</h1>
        <p class="qb-page-heading__description">{{ labels.subtitle }}</p>
      </div>
      <div class="qb-tracking__actions">
        <QbBadge v-if="orderId !== null" :tone="connectionTone">
          <Wifi v-if="connection === 'open'" :size="13" aria-hidden="true" />
          <WifiOff v-else :size="13" aria-hidden="true" />
          {{ connectionLabel }}
        </QbBadge>
        <Button
          v-if="orderId !== null"
          type="button"
          class="qb-button"
          :disabled="loading"
          @click="retryLoad"
        >
          <RefreshCw
            :size="16"
            :class="loading ? 'animate-spin motion-reduce:animate-none' : ''"
            aria-hidden="true"
          />
          <span>{{ labels.retry }}</span>
        </Button>
      </div>
    </header>

    <div v-if="orderId === null" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.invalidOrder"
        :description="labels.invalidOrderDescription"
      />
    </div>

    <QbLoadingPanel v-else-if="loading" :message="labels.loading" />

    <div v-else-if="errorStatus === 401 || errorStatus === 403" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.forbiddenTitle"
        :description="labels.forbiddenDescription"
        :action-label="labels.signIn"
        @action="emit('sign-in')"
      />
    </div>

    <div v-else-if="trackingQuery.isError.value" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.loadFailedTitle"
        :description="labels.loadFailedDescription"
        :action-label="labels.retry"
        @action="retryLoad"
      />
    </div>

    <div v-else-if="connection === 'closed' && !realtimeReady" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.loadFailedTitle"
        :description="lastError ? labels.loadFailedDescription : labels.closed"
        :action-label="labels.retry"
        @action="retryRealtime"
      />
    </div>

    <template v-else-if="snapshot">
      <section class="qb-tracking-progress qb-card" :aria-label="labels.progress">
        <header class="qb-tracking-progress__header">
          <div>
            <p class="qb-eyebrow">{{ labels.progress }}</p>
            <h2>{{ snapshot.storeName }}</h2>
          </div>
          <QbBadge :tone="orderStatusTone(snapshot.status)">
            {{ orderStatusLabel(snapshot.status, locale) }}
          </QbBadge>
        </header>

        <ol class="qb-tracking-steps">
          <li
            v-for="(status, index) in FULFILLMENT_STATUS_SEQUENCE"
            :key="status"
            :data-complete="index < fulfillmentProgress(snapshot.status) ? 'true' : undefined"
            :data-current="index === fulfillmentProgress(snapshot.status) - 1 ? 'true' : undefined"
          >
            <span class="qb-tracking-steps__marker">
              <CircleCheck
                v-if="index < fulfillmentProgress(snapshot.status)"
                :size="16"
                aria-hidden="true"
              />
              <ClipboardList v-else :size="15" aria-hidden="true" />
            </span>
            <span>{{ orderStatusLabel(status, locale) }}</span>
          </li>
        </ol>
      </section>

      <DeliveryMap :snapshot="snapshot" />

      <section class="qb-tracking-review" :aria-label="labels.reviewTitle">
        <slot name="review" :snapshot="snapshot" />
      </section>
    </template>
  </section>
</template>

<style scoped>
.qb-tracking {
  display: grid;
  gap: 1rem;
}

.qb-tracking__heading {
  align-items: flex-start;
  margin-bottom: 0;
}

.qb-tracking__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 0.5rem;
}

.qb-tracking-progress {
  display: grid;
  gap: 1.25rem;
}

.qb-tracking-progress__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
}

.qb-tracking-progress__header h2 {
  margin: 0.2rem 0 0;
  font-size: 1.05rem;
}

.qb-tracking-steps {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0.65rem;
  padding: 0;
  margin: 0;
  list-style: none;
}

.qb-tracking-steps li {
  position: relative;
  display: grid;
  gap: 0.45rem;
  justify-items: start;
  min-width: 0;
  color: #7a8b82;
  font-size: 0.75rem;
  font-weight: 600;
}

.qb-tracking-steps li:not(:last-child)::after {
  position: absolute;
  top: 0.75rem;
  left: 1.75rem;
  width: calc(100% - 1.35rem);
  height: 2px;
  background: #dce5df;
  content: '';
}

.qb-tracking-steps li[data-complete='true'] {
  color: #17563f;
}

.qb-tracking-steps li[data-complete='true']::after {
  background: var(--ui-primary);
}

.qb-tracking-steps__marker {
  position: relative;
  z-index: 1;
  display: grid;
  place-items: center;
  width: 1.6rem;
  height: 1.6rem;
  border: 1px solid #c8d5cc;
  border-radius: 50%;
  background: var(--ui-background);
}

.qb-tracking-steps li[data-complete='true'] .qb-tracking-steps__marker {
  border-color: var(--ui-primary);
  background: #dff0e7;
}

.qb-tracking-steps li[data-current='true'] .qb-tracking-steps__marker {
  outline: 3px solid rgb(31 122 92 / 18%);
  outline-offset: 2px;
}

.qb-tracking-review {
  display: grid;
  gap: 0.75rem;
}

@media (max-width: 639px) {
  .qb-tracking__heading,
  .qb-tracking-progress__header {
    flex-direction: column;
  }

  .qb-tracking-steps {
    grid-template-columns: 1fr;
  }

  .qb-tracking-steps li {
    grid-template-columns: 1.6rem 1fr;
    align-items: center;
    justify-items: start;
  }

  .qb-tracking-steps li:not(:last-child)::after {
    top: 1.6rem;
    left: 0.78rem;
    width: 2px;
    height: 0.65rem;
  }
}
</style>
