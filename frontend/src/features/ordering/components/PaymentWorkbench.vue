<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import { PaymentMethod } from '@/shared/api/generated/models/paymentMethod'
import type { PaymentMethod as PaymentMethodValue } from '@/shared/api/generated/models'
import { orderStatusLabel, orderStatusTone } from '@/shared/domain/orderStatus'
import { formatDateTime, formatMoney } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { useQueryClient } from '@tanstack/vue-query'
import {
  ArrowLeft,
  Banknote,
  CreditCard,
  LoaderCircle,
  ReceiptText,
  ShieldCheck,
  WalletCards,
} from '@lucide/vue'
import { computed, ref } from 'vue'
import { payOrderCommand } from '../commands'
import { orderingLabels } from '../labels'
import { useOrderDetailQuery } from '../queries'

const props = defineProps<{ orderId: number | null }>()
const emit = defineEmits<{
  'sign-in': []
  'open-orders': []
  'open-tracking': [orderId: number]
}>()

const labels = computed(() => orderingLabels[locale.value])
const queryClient = useQueryClient()
const orderIdRef = computed(() => props.orderId)
const orderQuery = useOrderDetailQuery(orderIdRef)
const selectedMethod = ref<PaymentMethodValue>(PaymentMethod.CARD)
const pending = ref(false)
const actionError = ref('')

const order = computed(() => orderQuery.data.value ?? null)
const errorStatus = computed(() => {
  const error = orderQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})
const paymentOptions = computed(() => [
  {
    value: PaymentMethod.CARD,
    label: labels.value.payment.card,
    description: labels.value.payment.cardDescription,
    icon: CreditCard,
  },
  {
    value: PaymentMethod.WALLET,
    label: labels.value.payment.wallet,
    description: labels.value.payment.walletDescription,
    icon: WalletCards,
  },
  {
    value: PaymentMethod.CASH,
    label: labels.value.payment.cash,
    description: labels.value.payment.cashDescription,
    icon: Banknote,
  },
])

async function pay(): Promise<void> {
  if (pending.value || props.orderId === null) return
  pending.value = true
  actionError.value = ''
  try {
    await payOrderCommand(queryClient, props.orderId, {
      paymentMethod: selectedMethod.value,
    })
    emit('open-tracking', props.orderId)
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      emit('sign-in')
    } else if (error instanceof ApiRequestError && error.status === 409) {
      actionError.value = labels.value.common.cartChanged
      await orderQuery.refetch()
    } else if (error instanceof ApiRequestError && error.status === 403) {
      emit('sign-in')
    } else {
      actionError.value = labels.value.payment.payFailed
    }
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <section class="qb-payment">
    <header class="qb-page-heading qb-payment__heading">
      <div>
        <p class="qb-eyebrow">{{ labels.payment.eyebrow }}</p>
        <h1 class="qb-page-heading__title">{{ labels.payment.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.payment.subtitle }}</p>
      </div>
      <Button type="button" class="qb-button" @click="emit('open-orders')">
        <ArrowLeft :size="15" aria-hidden="true" />
        <span>{{ labels.payment.backToOrders }}</span>
      </Button>
    </header>

    <div v-if="orderId === null" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.common.loadFailedTitle"
        :description="labels.common.loadFailedDescription"
      />
    </div>

    <div v-else-if="orderQuery.isPending.value" class="qb-card qb-payment__loading" role="status">
      <LoaderCircle :size="18" class="animate-spin motion-reduce:animate-none" aria-hidden="true" />
      <span>{{ labels.common.loading }}</span>
    </div>

    <div v-else-if="errorStatus === 401" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.common.signInTitle"
        :description="labels.common.signInDescription"
        :action-label="labels.common.signIn"
        @action="emit('sign-in')"
      />
    </div>

    <div v-else-if="errorStatus === 403" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.common.forbiddenTitle"
        :description="labels.common.forbiddenDescription"
      />
    </div>

    <div v-else-if="orderQuery.isError.value" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.common.loadFailedTitle"
        :description="labels.common.loadFailedDescription"
        :action-label="labels.common.retry"
        @action="orderQuery.refetch()"
      />
    </div>

    <div v-else-if="order && order.status !== 'PENDING_PAYMENT'" class="qb-inline-state">
      <QbState
        kind="empty"
        :title="labels.payment.notPendingTitle"
        :description="labels.payment.notPendingDescription"
        :action-label="labels.payment.viewTracking"
        @action="emit('open-tracking', order.orderId)"
      />
    </div>

    <div v-else-if="order" class="qb-payment__layout">
      <section class="qb-card qb-payment__order">
        <header class="qb-payment__order-header">
          <div>
            <p class="qb-eyebrow">{{ labels.payment.order }}</p>
            <h2>#{{ order.orderId }}</h2>
            <p>{{ order.storeName }}</p>
          </div>
          <QbBadge :tone="orderStatusTone(order.status)">
            {{ orderStatusLabel(order.status, locale) }}
          </QbBadge>
        </header>

        <dl class="qb-payment__meta">
          <div>
            <dt>{{ labels.payment.amount }}</dt>
            <dd>{{ formatMoney(order.totalAmount, locale) }}</dd>
          </div>
          <div>
            <dt>{{ labels.payment.order }}</dt>
            <dd>{{ formatDateTime(order.createdAt, locale) }}</dd>
          </div>
        </dl>

        <div class="qb-payment__items">
          <p>{{ labels.payment.items }}</p>
          <ul>
            <li v-for="item in order.items" :key="item.orderItemId">
              <span>{{ item.quantity }} × {{ item.itemName }}</span>
              <strong>
                {{ formatMoney(item.unitPrice * item.quantity, locale) }}
              </strong>
            </li>
          </ul>
        </div>
      </section>

      <section class="qb-card qb-payment__cashier">
        <header>
          <p class="qb-eyebrow">{{ labels.payment.paymentTitle }}</p>
          <h2>{{ formatMoney(order.totalAmount, locale) }}</h2>
        </header>

        <div class="qb-payment-options" role="group" :aria-label="labels.payment.paymentTitle">
          <button
            v-for="option in paymentOptions"
            :key="option.value"
            type="button"
            class="qb-payment-option"
            :aria-pressed="selectedMethod === option.value"
            :data-selected="selectedMethod === option.value ? 'true' : undefined"
            @click="selectedMethod = option.value"
          >
            <span class="qb-payment-option__icon" aria-hidden="true">
              <component :is="option.icon" :size="19" />
            </span>
            <span>
              <strong>{{ option.label }}</strong>
              <small>{{ option.description }}</small>
            </span>
          </button>
        </div>

        <p v-if="actionError" class="qb-alert qb-alert--danger" role="alert">{{ actionError }}</p>

        <Button
          type="button"
          class="qb-button qb-button--primary qb-payment__pay"
          data-variant="solid"
          :disabled="pending"
          @click="pay"
        >
          <LoaderCircle
            v-if="pending"
            :size="16"
            class="animate-spin motion-reduce:animate-none"
            aria-hidden="true"
          />
          <ShieldCheck v-else :size="16" aria-hidden="true" />
          <span>{{ pending ? labels.payment.paying : labels.payment.pay }}</span>
          <ReceiptText v-if="!pending" :size="16" aria-hidden="true" />
        </Button>
      </section>
    </div>
  </section>
</template>

<style scoped>
.qb-payment {
  display: grid;
  gap: 1rem;
}

.qb-payment__heading {
  margin: 0;
}

.qb-payment__loading {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  color: #52675c;
  font-size: 0.875rem;
}

.qb-payment__layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(19rem, 23rem);
  align-items: start;
  gap: 1rem;
}

.qb-payment__order,
.qb-payment__cashier {
  display: grid;
  gap: 1rem;
}

.qb-payment__order-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
}

.qb-payment__order-header h2,
.qb-payment__cashier h2 {
  margin: 0.15rem 0 0;
  font-size: 1.2rem;
  font-variant-numeric: tabular-nums;
}

.qb-payment__order-header p:last-child {
  margin: 0.25rem 0 0;
  color: #65786e;
  font-size: 0.82rem;
}

.qb-payment__meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
  padding: 0.85rem 0;
  margin: 0;
  border-top: 1px solid var(--ui-border);
  border-bottom: 1px solid var(--ui-border);
}

.qb-payment__meta dt {
  color: #65786e;
  font-size: 0.72rem;
  font-weight: 600;
}

.qb-payment__meta dd {
  margin: 0.2rem 0 0;
  color: #35483f;
  font-size: 0.86rem;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.qb-payment__items > p {
  margin: 0 0 0.5rem;
  color: #65786e;
  font-size: 0.75rem;
  font-weight: 650;
}

.qb-payment__items ul {
  display: grid;
  gap: 0.45rem;
  padding: 0;
  margin: 0;
  list-style: none;
}

.qb-payment__items li {
  display: flex;
  justify-content: space-between;
  gap: 0.75rem;
  color: #52675c;
  font-size: 0.8rem;
}

.qb-payment__items strong {
  color: var(--ui-foreground);
  font-variant-numeric: tabular-nums;
}

.qb-payment-options {
  display: grid;
  gap: 0.55rem;
}

.qb-payment-option {
  display: flex;
  align-items: center;
  gap: 0.7rem;
  width: 100%;
  padding: 0.7rem;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: #ffffff;
  color: #35483f;
  text-align: left;
}

.qb-payment-option[data-selected='true'] {
  border-color: var(--ui-primary);
  background: #eef6f1;
  box-shadow: 0 0 0 1px var(--ui-primary);
}

.qb-payment-option__icon {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 2.25rem;
  height: 2.25rem;
  border-radius: var(--ui-radius);
  background: #e4efe8;
  color: #17563f;
}

.qb-payment-option > span:last-child {
  display: grid;
  gap: 0.15rem;
  min-width: 0;
}

.qb-payment-option strong {
  font-size: 0.84rem;
}

.qb-payment-option small {
  color: #65786e;
  font-size: 0.72rem;
  line-height: 1.4;
}

.qb-payment__pay {
  width: 100%;
}

@media (max-width: 767px) {
  .qb-payment__heading {
    align-items: stretch;
  }

  .qb-payment__heading .qb-button {
    width: 100%;
  }

  .qb-payment__layout {
    grid-template-columns: 1fr;
  }
}
</style>
