<script setup lang="ts">
import { UserRole } from '@/shared/api/generated/models/userRole'
import { useCurrentUserQuery } from '../../queries'
import {
  createAddressCommand,
  deleteAddressCommand,
  saveProfileCommand,
  updateAddressCommand,
} from '../commands'
import { useProfileAddressesQuery } from '../queries'
import type { CustomerAddress, CustomerAddressCreateRequest } from '@/shared/api/generated/models'
import { ApiRequestError } from '@/shared/api/request'
import { locale } from '@/shared/i18n'
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldLabel } from '@ui-sdk/vue/field'
import { Input } from '@ui-sdk/vue/input'
import { useQueryClient } from '@tanstack/vue-query'
import { Check, LoaderCircle, MapPin, Pencil, Plus, Trash2, UserRound, X } from '@lucide/vue'
import { computed, reactive, ref, watch } from 'vue'
import { profileLabels } from '../labels'

interface Feedback {
  tone: 'success' | 'danger'
  message: string
}

interface AddressDraft {
  label: string
  recipientName: string
  recipientPhone: string
  city: string
  addressLine: string
  isDefault: boolean
}

const emit = defineEmits<{ 'sign-in': [] }>()

const labels = computed(() => profileLabels[locale.value])
const queryClient = useQueryClient()
const currentUserQuery = useCurrentUserQuery()
const user = computed(() => currentUserQuery.data.value ?? null)
const isCustomer = computed(() => user.value?.role === UserRole.CUSTOMER)
const addressesQuery = useProfileAddressesQuery(isCustomer)
const addresses = computed<CustomerAddress[]>(() => addressesQuery.data.value ?? [])
const addressErrorStatus = computed(() => {
  const error = addressesQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})

const profileForm = reactive({ fullName: '', phone: '' })
const profileBusy = ref(false)
const profileFeedback = ref<Feedback | null>(null)

const addressDraft = reactive<AddressDraft>({
  label: '',
  recipientName: '',
  recipientPhone: '',
  city: '',
  addressLine: '',
  isDefault: false,
})
const showAddressForm = ref(false)
const editingAddressId = ref<number | null>(null)
const addressFormBusy = ref(false)
const addressActionId = ref<number | null>(null)
const confirmingAddressId = ref<number | null>(null)
const addressFeedback = ref<Feedback | null>(null)

const roleLabel = computed(() => {
  if (!user.value) return ''
  if (user.value.role === UserRole.MERCHANT) return labels.value.roleMerchant
  if (user.value.role === UserRole.COURIER) return labels.value.roleCourier
  return labels.value.roleCustomer
})

watch(
  user,
  (next) => {
    if (!next) return
    profileForm.fullName = next.fullName
    profileForm.phone = next.phone
  },
  { immediate: true },
)

function errorStatus(error: unknown): number | null {
  return error instanceof ApiRequestError ? error.status : null
}

function profileErrorMessage(error: unknown): string {
  const status = errorStatus(error)
  if (status === 409) return labels.value.phoneConflict
  if (status === 401) {
    emit('sign-in')
    return labels.value.profileSaveFailed
  }
  return labels.value.profileSaveFailed
}

function addressErrorMessage(error: unknown, fallback: string): string {
  if (errorStatus(error) === 401) {
    emit('sign-in')
    return labels.value.addressSaveFailed
  }
  return fallback
}

async function saveProfile(): Promise<void> {
  if (profileBusy.value) return
  const fullName = profileForm.fullName.trim()
  const phone = profileForm.phone.trim()
  profileFeedback.value = null
  if (!fullName || !phone) {
    profileFeedback.value = { tone: 'danger', message: labels.value.profileSaveFailed }
    return
  }

  profileBusy.value = true
  try {
    await saveProfileCommand(queryClient, { fullName, phone })
    profileFeedback.value = { tone: 'success', message: labels.value.profileSaved }
  } catch (error) {
    profileFeedback.value = { tone: 'danger', message: profileErrorMessage(error) }
  } finally {
    profileBusy.value = false
  }
}

function blankAddressDraft(): AddressDraft {
  return {
    label: '',
    recipientName: '',
    recipientPhone: '',
    city: '',
    addressLine: '',
    isDefault: addresses.value.length === 0,
  }
}

function resetAddressForm(): void {
  showAddressForm.value = false
  editingAddressId.value = null
  Object.assign(addressDraft, blankAddressDraft())
}

function openCreateAddress(): void {
  editingAddressId.value = null
  confirmingAddressId.value = null
  addressFeedback.value = null
  Object.assign(addressDraft, blankAddressDraft())
  showAddressForm.value = true
}

function openEditAddress(address: CustomerAddress): void {
  editingAddressId.value = address.addressId
  confirmingAddressId.value = null
  addressFeedback.value = null
  Object.assign(addressDraft, {
    label: address.label,
    recipientName: address.recipientName,
    recipientPhone: address.recipientPhone,
    city: address.city,
    addressLine: address.addressLine,
    isDefault: address.isDefault,
  })
  showAddressForm.value = true
}

function validateAddressDraft(): boolean {
  const required = [
    addressDraft.label,
    addressDraft.recipientName,
    addressDraft.recipientPhone,
    addressDraft.city,
    addressDraft.addressLine,
  ]
  return required.every((value) => value.trim().length > 0)
}

function addressPayload(): CustomerAddressCreateRequest {
  return {
    label: addressDraft.label.trim(),
    recipientName: addressDraft.recipientName.trim(),
    recipientPhone: addressDraft.recipientPhone.trim(),
    city: addressDraft.city.trim(),
    addressLine: addressDraft.addressLine.trim(),
    isDefault: addressDraft.isDefault,
  }
}

async function submitAddress(): Promise<void> {
  if (addressFormBusy.value) return
  addressFeedback.value = null
  if (!validateAddressDraft()) {
    addressFeedback.value = { tone: 'danger', message: labels.value.addressSaveFailed }
    return
  }

  addressFormBusy.value = true
  try {
    const payload = addressPayload()
    if (editingAddressId.value === null) {
      await createAddressCommand(queryClient, payload)
    } else {
      await updateAddressCommand(queryClient, editingAddressId.value, payload)
    }
    addressFeedback.value = { tone: 'success', message: labels.value.addressSaved }
    resetAddressForm()
  } catch (error) {
    addressFeedback.value = {
      tone: 'danger',
      message: addressErrorMessage(error, labels.value.addressSaveFailed),
    }
  } finally {
    addressFormBusy.value = false
  }
}

async function setDefault(addressId: number): Promise<void> {
  if (addressActionId.value !== null) return
  addressActionId.value = addressId
  addressFeedback.value = null
  try {
    await updateAddressCommand(queryClient, addressId, { isDefault: true })
    addressFeedback.value = { tone: 'success', message: labels.value.addressSaved }
  } catch (error) {
    addressFeedback.value = {
      tone: 'danger',
      message: addressErrorMessage(error, labels.value.addressSaveFailed),
    }
  } finally {
    addressActionId.value = null
  }
}

async function removeAddress(addressId: number): Promise<void> {
  if (addressActionId.value !== null) return
  addressActionId.value = addressId
  addressFeedback.value = null
  try {
    await deleteAddressCommand(queryClient, addressId)
    confirmingAddressId.value = null
    if (editingAddressId.value === addressId) resetAddressForm()
    addressFeedback.value = { tone: 'success', message: labels.value.addressDeleted }
  } catch (error) {
    addressFeedback.value = {
      tone: 'danger',
      message: addressErrorMessage(error, labels.value.addressDeleteFailed),
    }
  } finally {
    addressActionId.value = null
  }
}
</script>

<template>
  <section class="qb-workbench qb-profile">
    <header class="qb-page-heading">
      <div>
        <p class="qb-eyebrow">{{ labels.eyebrow }}</p>
        <h1 class="qb-page-heading__title">{{ labels.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.subtitle }}</p>
      </div>
      <QbBadge v-if="user" tone="info">{{ roleLabel }}</QbBadge>
    </header>

    <div v-if="currentUserQuery.isPending.value" class="qb-card qb-loading-panel" role="status">
      <LoaderCircle :size="18" class="animate-spin motion-reduce:animate-none" aria-hidden="true" />
      <span>{{ labels.loading }}</span>
    </div>

    <div v-else-if="currentUserQuery.isError.value" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.loadFailedTitle"
        :description="labels.loadFailedDescription"
        :action-label="labels.retry"
        @action="currentUserQuery.refetch()"
      />
    </div>

    <div v-else-if="!user" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.signInTitle"
        :description="labels.signInDescription"
        :action-label="labels.signIn"
        @action="emit('sign-in')"
      />
    </div>

    <div v-else class="qb-profile-layout" :class="{ 'qb-profile-layout--customer': isCustomer }">
      <section class="qb-card qb-profile-card" :aria-label="labels.profileTitle">
        <header class="qb-profile-section-heading">
          <div>
            <p class="qb-eyebrow">{{ labels.profileTitle }}</p>
            <h2>{{ labels.profileTitle }}</h2>
            <p>{{ labels.profileDescription }}</p>
          </div>
        </header>

        <p
          v-if="profileFeedback"
          class="qb-alert"
          :class="profileFeedback.tone === 'success' ? 'qb-alert--success' : 'qb-alert--danger'"
          :role="profileFeedback.tone === 'success' ? 'status' : 'alert'"
        >
          {{ profileFeedback.message }}
        </p>

        <form class="qb-profile-form" @submit.prevent="saveProfile">
          <Field name="profile-full-name">
            <FieldLabel>{{ labels.fullName }}</FieldLabel>
            <Input
              v-model:value="profileForm.fullName"
              name="profile-full-name"
              :maxlength="80"
              :placeholder="labels.fullNamePlaceholder"
              autocomplete="name"
              required
              :disabled="profileBusy"
            />
          </Field>

          <div class="qb-profile-form__grid">
            <Field name="profile-phone">
              <FieldLabel>{{ labels.phone }}</FieldLabel>
              <Input
                v-model:value="profileForm.phone"
                name="profile-phone"
                type="tel"
                inputmode="tel"
                :maxlength="30"
                :placeholder="labels.phonePlaceholder"
                autocomplete="tel"
                required
                :disabled="profileBusy"
              />
            </Field>
            <Field name="profile-email">
              <FieldLabel>{{ labels.email }}</FieldLabel>
              <Input :value="user.email ?? ''" name="profile-email" type="email" disabled />
            </Field>
          </div>

          <p class="qb-field-hint">{{ labels.phoneHint }}</p>
          <p class="qb-field-hint">{{ labels.emailHint }}</p>

          <div class="qb-profile-form__actions">
            <Button
              type="submit"
              class="qb-button qb-button--primary"
              data-variant="solid"
              :disabled="profileBusy"
            >
              <LoaderCircle
                v-if="profileBusy"
                :size="16"
                class="animate-spin motion-reduce:animate-none"
                aria-hidden="true"
              />
              <Check v-else :size="16" aria-hidden="true" />
              <span>{{ profileBusy ? labels.savingProfile : labels.saveProfile }}</span>
            </Button>
          </div>
        </form>
      </section>

      <section
        v-if="isCustomer"
        class="qb-card qb-profile-addresses"
        :aria-label="labels.addressesTitle"
      >
        <header class="qb-profile-section-heading">
          <div>
            <p class="qb-eyebrow">{{ labels.addressesTitle }}</p>
            <h2>{{ labels.addressesTitle }}</h2>
            <p>{{ labels.addressesDescription }}</p>
          </div>
          <Button
            type="button"
            class="qb-button qb-button--primary"
            data-variant="solid"
            :disabled="addressFormBusy"
            @click="openCreateAddress"
          >
            <Plus :size="15" aria-hidden="true" />
            <span>{{ labels.addAddress }}</span>
          </Button>
        </header>

        <p
          v-if="addressFeedback"
          class="qb-alert"
          :class="addressFeedback.tone === 'success' ? 'qb-alert--success' : 'qb-alert--danger'"
          :role="addressFeedback.tone === 'success' ? 'status' : 'alert'"
        >
          {{ addressFeedback.message }}
        </p>

        <div v-if="addressesQuery.isPending.value" class="qb-card qb-loading-panel" role="status">
          <LoaderCircle
            :size="18"
            class="animate-spin motion-reduce:animate-none"
            aria-hidden="true"
          />
          <span>{{ labels.addressesTitle }}</span>
        </div>

        <div
          v-else-if="addressErrorStatus === 401 || addressErrorStatus === 403"
          class="qb-inline-state"
        >
          <QbState
            kind="forbidden"
            :title="labels.addressesTitle"
            :description="labels.addressForbidden"
            :action-label="addressErrorStatus === 401 ? labels.signIn : undefined"
            @action="emit('sign-in')"
          />
        </div>

        <div v-else-if="addressesQuery.isError.value" class="qb-inline-state">
          <QbState
            kind="error"
            :title="labels.addressesTitle"
            :description="labels.loadAddressesFailed"
            :action-label="labels.retry"
            @action="addressesQuery.refetch()"
          />
        </div>

        <div v-else>
          <div v-if="addresses.length === 0 && !showAddressForm" class="qb-inline-state">
            <QbState
              kind="empty"
              :title="labels.noAddresses"
              :description="labels.noAddressesDescription"
            />
          </div>

          <div v-else-if="addresses.length > 0" class="qb-profile-address-list">
            <article
              v-for="address in addresses"
              :key="address.addressId"
              class="qb-profile-address"
              :data-address-id="address.addressId"
              :data-default="address.isDefault ? 'true' : undefined"
            >
              <div class="qb-profile-address__copy">
                <header>
                  <strong>{{ address.label }}</strong>
                  <QbBadge v-if="address.isDefault" tone="info">
                    {{ labels.defaultBadge }}
                  </QbBadge>
                </header>
                <p>
                  <UserRound :size="14" aria-hidden="true" />
                  <span>{{ address.recipientName }} · {{ address.recipientPhone }}</span>
                </p>
                <p>
                  <MapPin :size="14" aria-hidden="true" />
                  <span>{{ address.addressLine }}, {{ address.city }}</span>
                </p>
              </div>

              <div class="qb-profile-address__actions">
                <Button
                  v-if="!address.isDefault"
                  type="button"
                  class="qb-button qb-profile-address__default"
                  :disabled="addressActionId !== null"
                  @click="setDefault(address.addressId)"
                >
                  <Check
                    v-if="addressActionId === address.addressId"
                    :size="14"
                    aria-hidden="true"
                  />
                  <span>{{ labels.setDefault }}</span>
                </Button>
                <Button
                  type="button"
                  class="qb-profile-icon-button"
                  :aria-label="`${labels.edit} ${address.label}`"
                  :title="labels.edit"
                  :disabled="addressActionId !== null || addressFormBusy"
                  @click="openEditAddress(address)"
                >
                  <Pencil :size="15" aria-hidden="true" />
                </Button>
                <template v-if="confirmingAddressId === address.addressId">
                  <Button
                    type="button"
                    class="qb-button qb-profile-address__danger"
                    :disabled="addressActionId !== null"
                    @click="removeAddress(address.addressId)"
                  >
                    <LoaderCircle
                      v-if="addressActionId === address.addressId"
                      :size="14"
                      class="animate-spin motion-reduce:animate-none"
                      aria-hidden="true"
                    />
                    <Trash2 v-else :size="14" aria-hidden="true" />
                    <span>{{ labels.deleteConfirm }}</span>
                  </Button>
                  <Button
                    type="button"
                    class="qb-profile-icon-button"
                    :aria-label="`${labels.cancel} ${address.label}`"
                    :title="labels.cancel"
                    :disabled="addressActionId !== null"
                    @click="confirmingAddressId = null"
                  >
                    <X :size="15" aria-hidden="true" />
                  </Button>
                </template>
                <Button
                  v-else
                  type="button"
                  class="qb-profile-icon-button"
                  :aria-label="`${labels.delete} ${address.label}`"
                  :title="labels.delete"
                  :disabled="addressActionId !== null || addressFormBusy"
                  @click="confirmingAddressId = address.addressId"
                >
                  <Trash2 :size="15" aria-hidden="true" />
                </Button>
              </div>
            </article>
          </div>

          <form
            v-if="showAddressForm"
            class="qb-profile-address-form"
            @submit.prevent="submitAddress"
          >
            <header>
              <h3>
                {{ editingAddressId === null ? labels.newAddressTitle : labels.editAddressTitle }}
              </h3>
            </header>
            <div class="qb-profile-address-form__grid">
              <Field name="address-label">
                <FieldLabel>{{ labels.label }}</FieldLabel>
                <Input
                  v-model:value="addressDraft.label"
                  name="address-label"
                  :maxlength="40"
                  :placeholder="labels.labelPlaceholder"
                  required
                />
              </Field>
              <Field name="address-recipient-name">
                <FieldLabel>{{ labels.recipientName }}</FieldLabel>
                <Input
                  v-model:value="addressDraft.recipientName"
                  name="address-recipient-name"
                  :maxlength="80"
                  :placeholder="labels.recipientNamePlaceholder"
                  required
                />
              </Field>
              <Field name="address-recipient-phone">
                <FieldLabel>{{ labels.recipientPhone }}</FieldLabel>
                <Input
                  v-model:value="addressDraft.recipientPhone"
                  name="address-recipient-phone"
                  type="tel"
                  inputmode="tel"
                  :maxlength="30"
                  :placeholder="labels.recipientPhonePlaceholder"
                  required
                />
              </Field>
              <Field name="address-city">
                <FieldLabel>{{ labels.city }}</FieldLabel>
                <Input
                  v-model:value="addressDraft.city"
                  name="address-city"
                  :maxlength="60"
                  :placeholder="labels.cityPlaceholder"
                  required
                />
              </Field>
              <Field name="address-line" class="qb-profile-address-form__wide">
                <FieldLabel>{{ labels.addressLine }}</FieldLabel>
                <Input
                  v-model:value="addressDraft.addressLine"
                  name="address-line"
                  :maxlength="255"
                  :placeholder="labels.addressLinePlaceholder"
                  required
                />
              </Field>
            </div>

            <label class="qb-profile-check">
              <input v-model="addressDraft.isDefault" type="checkbox" />
              <span>
                <strong>{{ labels.defaultAddress }}</strong>
                <small>{{ labels.defaultHint }}</small>
              </span>
            </label>

            <div class="qb-profile-address-form__actions">
              <Button
                type="submit"
                class="qb-button qb-button--primary"
                data-variant="solid"
                :disabled="addressFormBusy"
              >
                <LoaderCircle
                  v-if="addressFormBusy"
                  :size="16"
                  class="animate-spin motion-reduce:animate-none"
                  aria-hidden="true"
                />
                <Check v-else :size="16" aria-hidden="true" />
                <span>
                  {{ addressFormBusy ? labels.savingAddress : labels.saveAddress }}
                </span>
              </Button>
              <Button
                type="button"
                class="qb-button"
                :disabled="addressFormBusy"
                @click="resetAddressForm"
              >
                <X :size="15" aria-hidden="true" />
                <span>{{ labels.cancel }}</span>
              </Button>
            </div>
          </form>
        </div>
      </section>
    </div>
  </section>
</template>

<style scoped>
.qb-profile {
  display: grid;
  gap: 1.45rem;
}

.qb-profile-layout {
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.35fr);
  gap: 1.25rem;
  align-items: start;
}

.qb-profile-layout:not(.qb-profile-layout--customer) {
  grid-template-columns: minmax(0, 1fr);
  max-width: 48rem;
}

.qb-profile-card,
.qb-profile-addresses {
  display: grid;
  gap: 1rem;
  padding: 1.2rem;
}

.qb-profile-section-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.85rem;
  flex-wrap: wrap;
}

.qb-profile-section-heading h2 {
  margin: 0.2rem 0 0;
  font-size: 1.18rem;
  line-height: 1.25;
}

.qb-profile-section-heading p:not(.qb-eyebrow) {
  margin: 0.35rem 0 0;
  color: #65786e;
  font-size: 0.82rem;
  line-height: 1.55;
}

.qb-profile-form,
.qb-profile-address-form {
  display: grid;
  gap: 0.9rem;
}

.qb-profile-form__grid,
.qb-profile-address-form__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.85rem;
}

.qb-profile-address-form__wide {
  grid-column: 1 / -1;
}

.qb-profile-form__actions,
.qb-profile-address-form__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.6rem;
  align-items: center;
}

.qb-profile-address-form {
  margin-top: 0.25rem;
  padding: 1rem;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: #f7faf8;
}

.qb-profile-address-form h3 {
  margin: 0;
  font-size: 0.98rem;
}

.qb-profile-address-list {
  display: grid;
  gap: 0.7rem;
}

.qb-profile-address {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.8rem;
  padding: 0.85rem;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: var(--ui-background);
}

.qb-profile-address[data-default='true'] {
  border-color: #a6d3bd;
  box-shadow: inset 3px 0 0 var(--ui-primary);
}

.qb-profile-address__copy {
  min-width: 0;
  display: grid;
  gap: 0.32rem;
}

.qb-profile-address__copy header {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex-wrap: wrap;
}

.qb-profile-address__copy p {
  display: flex;
  align-items: flex-start;
  gap: 0.35rem;
  margin: 0;
  color: #52675c;
  font-size: 0.8rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.qb-profile-address__copy svg {
  flex: 0 0 auto;
  margin-top: 0.15rem;
}

.qb-profile-address__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
  gap: 0.35rem;
  flex: 0 0 auto;
}

.qb-profile-icon-button {
  width: 2.3rem;
  height: 2.3rem;
  padding: 0;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: var(--ui-background);
  color: #35483f;
}

.qb-profile-icon-button:hover {
  border-color: var(--ui-primary);
  color: var(--ui-primary);
}

.qb-profile-address__default {
  min-height: 2.3rem;
  padding: 0.4rem 0.65rem;
  font-size: 0.74rem;
}

.qb-profile-address__danger {
  min-height: 2.3rem;
  padding: 0.4rem 0.65rem;
  border-color: #e9bbb3;
  background: #f9e7e3;
  color: #8a3025;
  font-size: 0.74rem;
}

.qb-profile-check {
  display: flex;
  align-items: flex-start;
  gap: 0.55rem;
  padding: 0.55rem 0.65rem;
  border: 1px dashed var(--ui-border);
  border-radius: var(--ui-radius);
  cursor: pointer;
}

.qb-profile-check input {
  width: 1rem;
  height: 1rem;
  margin-top: 0.15rem;
  accent-color: var(--ui-primary);
}

.qb-profile-check span {
  display: grid;
  gap: 0.12rem;
}

.qb-profile-check strong {
  font-size: 0.82rem;
}

.qb-profile-check small {
  color: #65786e;
  font-size: 0.72rem;
  line-height: 1.45;
}

@media (max-width: 959px) {
  .qb-profile-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 639px) {
  .qb-profile-form__grid,
  .qb-profile-address-form__grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .qb-profile-address {
    flex-direction: column;
  }

  .qb-profile-address__actions {
    justify-content: flex-start;
  }

  .qb-profile-section-heading {
    flex-direction: column;
  }
}
</style>
