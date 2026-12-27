<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import { formatMoney } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldLabel } from '@ui-sdk/vue/field'
import { Input } from '@ui-sdk/vue/input'
import { Textarea } from '@ui-sdk/vue/textarea'
import { useQueryClient } from '@tanstack/vue-query'
import {
  ArrowLeft,
  Check,
  LoaderCircle,
  MapPin,
  Plus,
  ReceiptText,
  Trash2,
  UserRound,
} from '@lucide/vue'
import { computed, ref, watch } from 'vue'
import {
  createAddressCommand,
  createOrderCommand,
  deleteAddressCommand,
  setDefaultAddressCommand,
} from '../commands'
import { orderingLabels } from '../labels'
import { useAddressesQuery, useCartQuery } from '../queries'

const props = defineProps<{ storeId: number | null }>()
const emit = defineEmits<{
  back: []
  'sign-in': []
  created: [orderId: number]
}>()

const labels = computed(() => orderingLabels[locale.value])
const queryClient = useQueryClient()
const storeIdRef = computed(() => props.storeId)
const cartQuery = useCartQuery(storeIdRef)
const addressesQuery = useAddressesQuery()
const selectedAddressId = ref<number | null>(null)
const showAddressForm = ref(false)
const addressPending = ref(false)
const addressActionId = ref<number | null>(null)
const orderPending = ref(false)
const actionError = ref('')
const remark = ref('')
const label = ref('')
const recipientName = ref('')
const recipientPhone = ref('')
const city = ref('')
const addressLine = ref('')
const latitude = ref('')
const longitude = ref('')

const cart = computed(() => cartQuery.data.value ?? null)
const addresses = computed(() => addressesQuery.data.value ?? [])
const cartErrorStatus = computed(() => errorStatus(cartQuery.error.value))
const addressErrorStatus = computed(() => errorStatus(addressesQuery.error.value))
const cartHasUnavailable = computed(
  () => cart.value?.items.some((item) => !item.isAvailable) ?? false,
)
const canSubmit = computed(
  () =>
    storeIdRef.value !== null &&
    cart.value !== null &&
    cart.value.items.length > 0 &&
    cart.value.storeOpen &&
    !cartHasUnavailable.value &&
    selectedAddressId.value !== null &&
    !orderPending.value,
)

watch(
  addresses,
  (list) => {
    if (list.length === 0) {
      selectedAddressId.value = null
      showAddressForm.value = true
      return
    }
    if (!list.some((address) => address.addressId === selectedAddressId.value)) {
      selectedAddressId.value =
        list.find((address) => address.isDefault)?.addressId ?? list[0]?.addressId ?? null
    }
  },
  { immediate: true },
)

watch(
  () => [cartQuery.isError.value, addressesQuery.isError.value],
  () => {
    if (cartErrorStatus.value === 401 || addressErrorStatus.value === 401) emit('sign-in')
  },
)

function errorStatus(error: unknown): number | null {
  return error instanceof ApiRequestError ? error.status : null
}

async function submitAddress(): Promise<void> {
  if (addressPending.value) return
  const latitudeValue = Number(latitude.value)
  const longitudeValue = Number(longitude.value)
  if (
    !latitude.value.trim() ||
    !longitude.value.trim() ||
    !Number.isFinite(latitudeValue) ||
    !Number.isFinite(longitudeValue) ||
    latitudeValue < -90 ||
    latitudeValue > 90 ||
    longitudeValue < -180 ||
    longitudeValue > 180
  ) {
    actionError.value = labels.value.common.invalidCoordinates
    return
  }
  addressPending.value = true
  actionError.value = ''
  try {
    const address = await createAddressCommand(queryClient, {
      label: label.value.trim(),
      recipientName: recipientName.value.trim(),
      recipientPhone: recipientPhone.value.trim(),
      city: city.value.trim(),
      addressLine: addressLine.value.trim(),
      latitude: latitudeValue,
      longitude: longitudeValue,
    })
    selectedAddressId.value = address.addressId
    label.value = ''
    recipientName.value = ''
    recipientPhone.value = ''
    city.value = ''
    addressLine.value = ''
    latitude.value = ''
    longitude.value = ''
    showAddressForm.value = false
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) emit('sign-in')
    else actionError.value = labels.value.common.loadFailedDescription
  } finally {
    addressPending.value = false
  }
}

async function setDefault(addressId: number): Promise<void> {
  if (addressActionId.value !== null) return
  addressActionId.value = addressId
  actionError.value = ''
  try {
    await setDefaultAddressCommand(queryClient, addressId)
    selectedAddressId.value = addressId
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) emit('sign-in')
    else actionError.value = labels.value.common.loadFailedDescription
  } finally {
    addressActionId.value = null
  }
}

async function removeAddress(addressId: number): Promise<void> {
  if (addressActionId.value !== null) return
  addressActionId.value = addressId
  actionError.value = ''
  try {
    await deleteAddressCommand(queryClient, addressId)
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) emit('sign-in')
    else actionError.value = labels.value.common.loadFailedDescription
  } finally {
    addressActionId.value = null
  }
}

async function submitOrder(): Promise<void> {
  if (!canSubmit.value || storeIdRef.value === null || selectedAddressId.value === null) {
    if (selectedAddressId.value === null) actionError.value = labels.value.checkout.chooseAddress
    return
  }
  orderPending.value = true
  actionError.value = ''
  try {
    const order = await createOrderCommand(queryClient, {
      storeId: storeIdRef.value,
      addressId: selectedAddressId.value,
      remark: remark.value.trim() || null,
    })
    emit('created', order.orderId)
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      emit('sign-in')
    } else if (error instanceof ApiRequestError && (error.status === 409 || error.status === 404)) {
      actionError.value = labels.value.common.cartChanged
      await Promise.all([cartQuery.refetch(), addressesQuery.refetch()])
    } else if (error instanceof ApiRequestError && error.status === 403) {
      emit('sign-in')
    } else {
      actionError.value = labels.value.checkout.createFailed
    }
  } finally {
    orderPending.value = false
  }
}
</script>

<template>
  <section class="qb-checkout">
    <header class="qb-page-heading qb-checkout__heading">
      <div>
        <Button type="button" class="qb-button qb-checkout__back" @click="emit('back')">
          <ArrowLeft :size="15" aria-hidden="true" />
          <span>{{ labels.checkout.backToMenu }}</span>
        </Button>
        <p class="qb-eyebrow">{{ labels.checkout.eyebrow }}</p>
        <h1 class="qb-page-heading__title">{{ labels.checkout.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.checkout.subtitle }}</p>
      </div>
    </header>

    <div v-if="storeId === null" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.common.loadFailedTitle"
        :description="labels.common.loadFailedDescription"
      />
    </div>

    <div
      v-else-if="cartQuery.isPending.value || addressesQuery.isPending.value"
      class="qb-card qb-checkout__loading"
      role="status"
    >
      <LoaderCircle :size="18" class="animate-spin motion-reduce:animate-none" aria-hidden="true" />
      <span>{{ labels.common.loading }}</span>
    </div>

    <div v-else-if="cartErrorStatus === 401 || addressErrorStatus === 401" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.common.signInTitle"
        :description="labels.common.signInDescription"
        :action-label="labels.common.signIn"
        @action="emit('sign-in')"
      />
    </div>

    <div v-else-if="cartErrorStatus === 403 || addressErrorStatus === 403" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.common.forbiddenTitle"
        :description="labels.common.forbiddenDescription"
      />
    </div>

    <div
      v-else-if="cartQuery.isError.value || addressesQuery.isError.value"
      class="qb-inline-state"
    >
      <QbState
        kind="error"
        :title="labels.common.loadFailedTitle"
        :description="labels.common.loadFailedDescription"
        :action-label="labels.common.retry"
        @action="
          () => {
            cartQuery.refetch()
            addressesQuery.refetch()
          }
        "
      />
    </div>

    <div v-else-if="!cart || cart.items.length === 0" class="qb-inline-state">
      <QbState
        kind="empty"
        :title="labels.store.cartEmptyTitle"
        :description="labels.checkout.emptyCart"
        :action-label="labels.checkout.backToMenu"
        @action="emit('back')"
      />
    </div>

    <div v-else class="qb-checkout__layout">
      <section class="qb-checkout__addresses">
        <header class="qb-checkout__section-heading">
          <div>
            <h2>{{ labels.checkout.addressTitle }}</h2>
            <p>{{ labels.checkout.addressDescription }}</p>
          </div>
          <Button type="button" class="qb-button" @click="showAddressForm = !showAddressForm">
            <Plus :size="15" aria-hidden="true" />
            <span>{{ labels.checkout.addAddress }}</span>
          </Button>
        </header>

        <div v-if="addresses.length === 0" class="qb-inline-state">
          <QbState
            kind="empty"
            :title="labels.checkout.noAddress"
            :description="labels.checkout.addressDescription"
          />
        </div>

        <div v-else class="qb-address-grid">
          <article
            v-for="address in addresses"
            :key="address.addressId"
            class="qb-card qb-address-card"
            :data-selected="selectedAddressId === address.addressId ? 'true' : undefined"
            :data-address-id="address.addressId"
          >
            <button
              type="button"
              class="qb-address-card__select"
              :aria-pressed="selectedAddressId === address.addressId"
              @click="selectedAddressId = address.addressId"
            >
              <span class="qb-address-card__check" aria-hidden="true">
                <Check v-if="selectedAddressId === address.addressId" :size="14" />
              </span>
              <span class="qb-address-card__copy">
                <span class="qb-address-card__title">
                  <strong>{{ address.label }}</strong>
                  <QbBadge v-if="address.isDefault" tone="info">
                    {{ labels.checkout.defaultBadge }}
                  </QbBadge>
                </span>
                <span><UserRound :size="14" aria-hidden="true" /> {{ address.recipientName }}</span>
                <span>{{ address.recipientPhone }}</span>
                <span>
                  <MapPin :size="14" aria-hidden="true" />
                  {{ address.addressLine }}, {{ address.city }}
                </span>
              </span>
            </button>
            <footer class="qb-address-card__actions">
              <Button
                v-if="!address.isDefault"
                type="button"
                class="qb-button"
                :disabled="addressActionId !== null"
                @click="setDefault(address.addressId)"
              >
                {{ labels.checkout.setDefault }}
              </Button>
              <Button
                type="button"
                class="qb-address-card__delete"
                :aria-label="labels.checkout.deleteAddress"
                :title="labels.checkout.deleteAddress"
                :disabled="addressActionId !== null"
                @click="removeAddress(address.addressId)"
              >
                <Trash2 :size="15" aria-hidden="true" />
              </Button>
            </footer>
          </article>
        </div>

        <form
          v-if="showAddressForm || addresses.length === 0"
          class="qb-card qb-checkout__address-form"
          @submit.prevent="submitAddress"
        >
          <header>
            <h3>{{ labels.checkout.newAddressTitle }}</h3>
          </header>
          <div class="qb-checkout__form-grid">
            <Field name="checkout-address-label">
              <FieldLabel>{{ labels.checkout.label }}</FieldLabel>
              <Input
                v-model:value="label"
                name="checkout-address-label"
                maxlength="40"
                :placeholder="labels.checkout.labelPlaceholder"
                required
              />
            </Field>
            <Field name="checkout-recipient-name">
              <FieldLabel>{{ labels.checkout.recipientName }}</FieldLabel>
              <Input
                v-model:value="recipientName"
                name="checkout-recipient-name"
                maxlength="80"
                :placeholder="labels.checkout.recipientNamePlaceholder"
                required
              />
            </Field>
            <Field name="checkout-recipient-phone">
              <FieldLabel>{{ labels.checkout.recipientPhone }}</FieldLabel>
              <Input
                v-model:value="recipientPhone"
                name="checkout-recipient-phone"
                type="tel"
                inputmode="tel"
                maxlength="30"
                :placeholder="labels.checkout.recipientPhonePlaceholder"
                required
              />
            </Field>
            <Field name="checkout-city">
              <FieldLabel>{{ labels.checkout.city }}</FieldLabel>
              <Input
                v-model:value="city"
                name="checkout-city"
                maxlength="60"
                :placeholder="labels.checkout.cityPlaceholder"
                required
              />
            </Field>
            <Field name="checkout-address-line" class="qb-checkout__field-wide">
              <FieldLabel>{{ labels.checkout.addressLine }}</FieldLabel>
              <Input
                v-model:value="addressLine"
                name="checkout-address-line"
                maxlength="255"
                :placeholder="labels.checkout.addressLinePlaceholder"
                required
              />
            </Field>
            <Field name="checkout-address-latitude">
              <FieldLabel>{{ labels.checkout.latitude }}</FieldLabel>
              <Input
                v-model:value="latitude"
                name="checkout-address-latitude"
                type="number"
                inputmode="decimal"
                min="-90"
                max="90"
                step="0.0000001"
                required
              />
            </Field>
            <Field name="checkout-address-longitude">
              <FieldLabel>{{ labels.checkout.longitude }}</FieldLabel>
              <Input
                v-model:value="longitude"
                name="checkout-address-longitude"
                type="number"
                inputmode="decimal"
                min="-180"
                max="180"
                step="0.0000001"
                required
              />
            </Field>
          </div>
          <Button
            type="submit"
            class="qb-button qb-button--primary"
            data-variant="solid"
            :disabled="addressPending"
          >
            <LoaderCircle
              v-if="addressPending"
              :size="16"
              class="animate-spin motion-reduce:animate-none"
              aria-hidden="true"
            />
            <Plus v-else :size="16" aria-hidden="true" />
            <span>
              {{ addressPending ? labels.checkout.savingAddress : labels.checkout.saveAddress }}
            </span>
          </Button>
        </form>
      </section>

      <aside class="qb-card qb-checkout__summary">
        <header>
          <p class="qb-eyebrow">{{ labels.checkout.summaryTitle }}</p>
          <h2>{{ cart.storeName }}</h2>
          <p>{{ labels.checkout.summaryDescription }}</p>
        </header>

        <ul class="qb-checkout-items">
          <li v-for="item in cart.items" :key="item.itemId">
            <span>{{ item.quantity }} × {{ item.name }}</span>
            <strong>{{ formatMoney(item.lineTotal, locale) }}</strong>
          </li>
        </ul>

        <dl class="qb-checkout-total">
          <div>
            <dt>{{ labels.checkout.subtotal }}</dt>
            <dd>{{ formatMoney(cart.subtotal, locale) }}</dd>
          </div>
          <div>
            <dt>{{ labels.checkout.delivery }}</dt>
            <dd>{{ labels.checkout.deliveryFree }}</dd>
          </div>
          <div class="qb-checkout-total__grand">
            <dt>{{ labels.checkout.total }}</dt>
            <dd>{{ formatMoney(cart.subtotal, locale) }}</dd>
          </div>
        </dl>

        <Field name="checkout-order-note">
          <FieldLabel>{{ labels.checkout.orderNote }}</FieldLabel>
          <Textarea
            v-model:value="remark"
            name="checkout-order-note"
            auto-resize
            :maxlength="255"
            :placeholder="labels.checkout.orderNotePlaceholder"
          />
        </Field>

        <p v-if="!cart.storeOpen" class="qb-alert qb-alert--danger" role="alert">
          {{ labels.store.closedNotice }}
        </p>
        <p v-else-if="cartHasUnavailable" class="qb-alert qb-alert--danger" role="alert">
          {{ labels.store.unavailableNotice }}
        </p>
        <p v-if="actionError" class="qb-alert qb-alert--danger" role="alert">{{ actionError }}</p>

        <Button
          type="button"
          class="qb-button qb-button--primary qb-checkout__submit"
          data-variant="solid"
          :disabled="!canSubmit"
          @click="submitOrder"
        >
          <LoaderCircle
            v-if="orderPending"
            :size="16"
            class="animate-spin motion-reduce:animate-none"
            aria-hidden="true"
          />
          <ReceiptText v-else :size="16" aria-hidden="true" />
          <span>
            {{ orderPending ? labels.checkout.submitting : labels.checkout.submit }}
          </span>
        </Button>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.qb-checkout {
  display: grid;
  gap: 1rem;
}

.qb-checkout__heading {
  margin: 0;
}

.qb-checkout__back {
  min-height: 2rem;
  padding: 0.3rem 0.55rem;
  margin-bottom: 0.65rem;
  font-size: 0.75rem;
}

.qb-checkout__loading {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  color: #52675c;
  font-size: 0.875rem;
}

.qb-checkout__layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(19rem, 23rem);
  align-items: start;
  gap: 1rem;
}

.qb-checkout__addresses {
  display: grid;
  gap: 1rem;
  min-width: 0;
}

.qb-checkout__section-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
}

.qb-checkout__section-heading h2,
.qb-checkout__summary h2 {
  margin: 0;
  font-size: 1rem;
}

.qb-checkout__section-heading p,
.qb-checkout__summary header > p:last-child {
  margin: 0.25rem 0 0;
  color: #65786e;
  font-size: 0.8rem;
  line-height: 1.55;
}

.qb-address-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 17rem), 1fr));
  gap: 0.75rem;
}

.qb-address-card {
  display: grid;
  gap: 0.55rem;
  padding: 0.85rem;
}

.qb-address-card[data-selected='true'] {
  border-color: var(--ui-primary);
  box-shadow: 0 0 0 1px var(--ui-primary);
}

.qb-address-card__select {
  display: flex;
  align-items: flex-start;
  gap: 0.65rem;
  width: 100%;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  text-align: left;
}

.qb-address-card__check {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 1.25rem;
  height: 1.25rem;
  margin-top: 0.08rem;
  border: 1px solid #aebfb4;
  border-radius: 50%;
  color: #ffffff;
}

.qb-address-card[data-selected='true'] .qb-address-card__check {
  border-color: var(--ui-primary);
  background: var(--ui-primary);
}

.qb-address-card__copy {
  display: grid;
  gap: 0.3rem;
  min-width: 0;
  color: #52675c;
  font-size: 0.76rem;
  line-height: 1.45;
}

.qb-address-card__copy > span {
  display: inline-flex;
  align-items: flex-start;
  gap: 0.3rem;
  overflow-wrap: anywhere;
}

.qb-address-card__copy svg {
  flex: 0 0 auto;
  margin-top: 0.08rem;
}

.qb-address-card__title {
  display: flex !important;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.4rem;
}

.qb-address-card__title strong {
  color: var(--ui-foreground);
  font-size: 0.86rem;
}

.qb-address-card__actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 0.45rem;
  padding-top: 0.5rem;
  border-top: 1px solid #e7ede9;
}

.qb-address-card__actions .qb-button {
  min-height: 2rem;
  padding: 0.3rem 0.55rem;
  font-size: 0.72rem;
}

.qb-address-card__actions .qb-address-card__delete {
  width: 2rem;
  padding: 0;
  color: #9b3c2d;
}

.qb-checkout__address-form {
  display: grid;
  gap: 0.85rem;
}

.qb-checkout__address-form h3 {
  margin: 0;
  font-size: 0.92rem;
}

.qb-checkout__form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.8rem;
}

.qb-checkout__field-wide {
  grid-column: 1 / -1;
}

.qb-checkout__summary {
  position: sticky;
  top: 1rem;
  display: grid;
  gap: 0.9rem;
}

.qb-checkout__summary header > p:last-child {
  margin-bottom: 0;
}

.qb-checkout-items {
  display: grid;
  gap: 0.5rem;
  padding: 0.75rem 0;
  margin: 0;
  border-top: 1px solid var(--ui-border);
  border-bottom: 1px solid var(--ui-border);
  list-style: none;
}

.qb-checkout-items li {
  display: flex;
  justify-content: space-between;
  gap: 0.75rem;
  color: #52675c;
  font-size: 0.78rem;
  line-height: 1.45;
}

.qb-checkout-items strong {
  flex: 0 0 auto;
  color: var(--ui-foreground);
  font-variant-numeric: tabular-nums;
}

.qb-checkout-total {
  display: grid;
  gap: 0.4rem;
  margin: 0;
}

.qb-checkout-total div {
  display: flex;
  justify-content: space-between;
  gap: 0.75rem;
}

.qb-checkout-total dt {
  color: #65786e;
  font-size: 0.78rem;
}

.qb-checkout-total dd {
  margin: 0;
  font-size: 0.82rem;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.qb-checkout-total__grand {
  padding-top: 0.55rem;
  margin-top: 0.15rem;
  border-top: 1px solid var(--ui-border);
}

.qb-checkout-total__grand dt,
.qb-checkout-total__grand dd {
  color: var(--ui-foreground);
  font-size: 0.92rem;
  font-weight: 750;
}

.qb-checkout__submit {
  width: 100%;
}

@media (max-width: 899px) {
  .qb-checkout__layout {
    grid-template-columns: 1fr;
  }

  .qb-checkout__summary {
    position: static;
  }
}

@media (max-width: 639px) {
  .qb-checkout__section-heading {
    align-items: stretch;
    flex-direction: column;
  }

  .qb-checkout__section-heading .qb-button {
    width: 100%;
  }

  .qb-checkout__form-grid {
    grid-template-columns: 1fr;
  }

  .qb-checkout__field-wide {
    grid-column: auto;
  }
}
</style>
