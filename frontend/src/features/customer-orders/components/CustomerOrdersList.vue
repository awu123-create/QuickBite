<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import { cancelOrder as cancelCustomerOrder } from '@/shared/api/generated/endpoints/customer-orders/customer-orders'
import { orderStatusLabel, orderStatusTone } from '@/shared/domain/orderStatus'
import { formatDateTime, formatMoney } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import {
  ArrowRight,
  Clock,
  CreditCard,
  LoaderCircle,
  MapPin,
  RefreshCw,
  Store,
  X,
} from '@lucide/vue'
import { computed, ref } from 'vue'
import { customerOrderLabels } from '../labels'
import { useCustomerOrdersQuery } from '../queries'

const emit = defineEmits<{
  'open-order': [orderId: number]
  'open-payment': [orderId: number]
  'sign-in': []
}>()

const labels = computed(() => customerOrderLabels[locale.value])
const ordersQuery = useCustomerOrdersQuery()
const orders = computed(() => ordersQuery.data.value ?? [])
const cancellingOrderId = ref<number | null>(null)
const confirmCancelOrderId = ref<number | null>(null)
const actionError = ref('')
const errorStatus = computed(() => {
  const error = ordersQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})

function refreshOrders(): void {
  void ordersQuery.refetch()
}

function openPayment(orderId: number): void {
  actionError.value = ''
  emit('open-payment', orderId)
}

async function cancelOrder(orderId: number): Promise<void> {
  if (cancellingOrderId.value !== null) return
  if (confirmCancelOrderId.value !== orderId) {
    confirmCancelOrderId.value = orderId
    actionError.value = ''
    return
  }
  cancellingOrderId.value = orderId
  actionError.value = ''
  try {
    await cancelCustomerOrder(orderId)
    confirmCancelOrderId.value = null
    await ordersQuery.refetch()
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      emit('sign-in')
    } else if (error instanceof ApiRequestError && error.status === 409) {
      actionError.value = labels.value.actionFailed
      confirmCancelOrderId.value = null
      await ordersQuery.refetch()
    } else {
      actionError.value = labels.value.actionFailed
    }
  } finally {
    cancellingOrderId.value = null
  }
}
</script>

<template>
  <section class="qb-customer-orders">
    <header class="qb-page-heading qb-customer-orders__heading">
      <div>
        <p class="qb-eyebrow">{{ labels.eyebrow }}</p>
        <h1 class="qb-page-heading__title">{{ labels.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.subtitle }}</p>
      </div>
      <Button
        type="button"
        class="qb-button"
        :disabled="ordersQuery.isFetching.value"
        @click="refreshOrders"
      >
        <RefreshCw
          :size="16"
          :class="ordersQuery.isFetching.value ? 'animate-spin motion-reduce:animate-none' : ''"
          aria-hidden="true"
        />
        <span>{{ ordersQuery.isFetching.value ? labels.refreshing : labels.refresh }}</span>
      </Button>
    </header>

    <div
      v-if="ordersQuery.isPending.value"
      class="qb-card qb-customer-orders__loading"
      role="status"
      aria-live="polite"
    >
      <LoaderCircle :size="18" class="animate-spin motion-reduce:animate-none" aria-hidden="true" />
      <span>{{ labels.loading }}</span>
    </div>

    <div v-else-if="errorStatus === 401" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.signInTitle"
        :description="labels.signInDescription"
        :action-label="labels.signIn"
        @action="emit('sign-in')"
      />
    </div>

    <div v-else-if="errorStatus === 403" class="qb-inline-state">
      <QbState kind="forbidden" :title="labels.roleTitle" :description="labels.roleDescription" />
    </div>

    <div v-else-if="ordersQuery.isError.value" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.loadFailedTitle"
        :description="labels.loadFailedDescription"
        :action-label="labels.retry"
        @action="refreshOrders"
      />
    </div>

    <div v-else-if="orders.length === 0" class="qb-inline-state">
      <QbState kind="empty" :title="labels.emptyTitle" :description="labels.emptyDescription" />
    </div>

    <template v-else>
      <p v-if="actionError" class="qb-alert qb-alert--danger" role="alert">{{ actionError }}</p>
      <div class="qb-customer-orders__list">
        <article
          v-for="order in orders"
          :key="order.orderId"
          class="qb-card qb-customer-order"
          :data-order-id="order.orderId"
        >
          <header class="qb-customer-order__header">
            <div>
              <p class="qb-customer-order__eyebrow">{{ labels.order }}</p>
              <h2>#{{ order.orderId }}</h2>
              <p class="qb-customer-order__store">
                <Store :size="15" aria-hidden="true" />
                <span>{{ order.storeName }}</span>
              </p>
            </div>
            <QbBadge :tone="orderStatusTone(order.status)">
              {{ orderStatusLabel(order.status, locale) }}
            </QbBadge>
          </header>

          <dl class="qb-customer-order__meta">
            <div>
              <dt>{{ labels.total }}</dt>
              <dd class="qb-customer-order__amount">
                {{ formatMoney(order.totalAmount, locale) }}
              </dd>
            </div>
            <div>
              <dt>{{ labels.itemCount }}</dt>
              <dd>{{ order.itemCount }}</dd>
            </div>
            <div class="qb-customer-order__meta-wide">
              <dt>{{ labels.deliveryAddress }}</dt>
              <dd>
                <MapPin :size="14" aria-hidden="true" />
                <span>{{ order.deliveryAddress }}</span>
              </dd>
            </div>
            <div>
              <dt>{{ labels.placedAt }}</dt>
              <dd>
                <Clock :size="14" aria-hidden="true" />
                <span>{{ formatDateTime(order.createdAt, locale) }}</span>
              </dd>
            </div>
            <div v-if="order.paidAt">
              <dt>{{ labels.paidAt }}</dt>
              <dd>{{ formatDateTime(order.paidAt, locale) }}</dd>
            </div>
          </dl>

          <footer
            class="qb-customer-order__footer"
            :class="{ 'qb-customer-order__footer--pending': order.status === 'PENDING_PAYMENT' }"
          >
            <template v-if="order.status === 'PENDING_PAYMENT'">
              <Button
                type="button"
                class="qb-button qb-customer-order__cancel"
                :disabled="cancellingOrderId !== null"
                @click="cancelOrder(order.orderId)"
              >
                <LoaderCircle
                  v-if="cancellingOrderId === order.orderId"
                  :size="15"
                  class="animate-spin motion-reduce:animate-none"
                  aria-hidden="true"
                />
                <X v-else :size="15" aria-hidden="true" />
                <span>
                  {{
                    cancellingOrderId === order.orderId
                      ? labels.cancelling
                      : confirmCancelOrderId === order.orderId
                        ? labels.confirmCancel
                        : labels.cancelOrder
                  }}
                </span>
              </Button>
              <Button
                v-if="confirmCancelOrderId === order.orderId"
                type="button"
                class="qb-button"
                :disabled="cancellingOrderId !== null"
                @click="confirmCancelOrderId = null"
              >
                {{ labels.keepOrder }}
              </Button>
              <Button
                type="button"
                class="qb-button qb-button--primary"
                data-variant="solid"
                @click="openPayment(order.orderId)"
              >
                <CreditCard :size="16" aria-hidden="true" />
                <span>{{ labels.payNow }}</span>
              </Button>
            </template>
            <Button
              type="button"
              class="qb-button"
              :class="{ 'qb-button--primary': order.status !== 'PENDING_PAYMENT' }"
              :data-variant="order.status !== 'PENDING_PAYMENT' ? 'solid' : undefined"
              @click="emit('open-order', order.orderId)"
            >
              <span>{{ labels.openOrder }}</span>
              <ArrowRight :size="16" aria-hidden="true" />
            </Button>
          </footer>
        </article>
      </div>
    </template>
  </section>
</template>

<style scoped>
.qb-customer-orders {
  display: grid;
  gap: 1rem;
}

.qb-customer-orders__heading {
  align-items: flex-start;
  margin: 0;
}

.qb-customer-orders__loading {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  color: #52675c;
  font-size: 0.875rem;
}

.qb-customer-orders__list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 23rem), 1fr));
  gap: 1rem;
}

.qb-customer-order {
  display: flex;
  flex-direction: column;
  gap: 1rem;
  min-width: 0;
}

.qb-customer-order__header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
}

.qb-customer-order__eyebrow {
  margin: 0;
  color: #65786e;
  font-size: 0.72rem;
  font-weight: 650;
}

.qb-customer-order h2 {
  margin: 0.15rem 0 0;
  font-size: 1.25rem;
  line-height: 1.25;
}

.qb-customer-order__store {
  display: flex;
  align-items: flex-start;
  gap: 0.35rem;
  margin: 0.45rem 0 0;
  color: #35483f;
  font-size: 0.85rem;
  font-weight: 600;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.qb-customer-order__store svg {
  flex: 0 0 auto;
  margin-top: 0.1rem;
}

.qb-customer-order__meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.85rem;
  padding-top: 0.9rem;
  margin: 0;
  border-top: 1px solid var(--ui-border);
}

.qb-customer-order__meta > div {
  min-width: 0;
}

.qb-customer-order__meta-wide {
  grid-column: 1 / -1;
}

.qb-customer-order__meta dt {
  margin: 0;
  color: #65786e;
  font-size: 0.72rem;
  font-weight: 600;
}

.qb-customer-order__meta dd {
  display: flex;
  align-items: flex-start;
  gap: 0.35rem;
  margin: 0.25rem 0 0;
  color: #35483f;
  font-size: 0.82rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.qb-customer-order__meta dd svg {
  flex: 0 0 auto;
  margin-top: 0.12rem;
}

.qb-customer-order__amount {
  color: var(--ui-foreground);
  font-size: 0.95rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.qb-customer-order__footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 0.5rem;
  margin-top: auto;
}

.qb-customer-order__cancel {
  color: #8a3025;
}

@media (max-width: 639px) {
  .qb-customer-orders__heading .qb-button {
    width: 100%;
  }

  .qb-customer-order__footer:not(.qb-customer-order__footer--pending) .qb-button {
    width: 100%;
  }

  .qb-customer-order__footer--pending .qb-button {
    flex: 1 1 9rem;
  }
}
</style>
