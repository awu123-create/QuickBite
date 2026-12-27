<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import type { AuthUser, RegisterRequest } from '@/shared/api/generated/models'
import { UserRole } from '@/shared/api/generated/models/userRole'
import { VehicleType } from '@/shared/api/generated/models/vehicleType'
import { locale } from '@/shared/i18n'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldDescription, FieldLabel } from '@ui-sdk/vue/field'
import { Input } from '@ui-sdk/vue/input'
import {
  PasswordInput,
  PasswordInputControl,
  PasswordInputToggle,
} from '@ui-sdk/vue/password-input'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectItemIndicator,
  SelectTrigger,
  SelectValue,
} from '@ui-sdk/vue/select'
import { Tabs, TabsIndicator, TabsList, TabsPanel, TabsTab } from '@ui-sdk/vue/tabs'
import { useQueryClient } from '@tanstack/vue-query'
import { Check, ChevronDown, Eye, LoaderCircle, LockKeyhole } from '@lucide/vue'
import { computed, ref } from 'vue'
import { authLabels } from '../labels'
import { registerAccountAndSignIn, signInWithPassword } from '../queries'

type AuthMode = 'login' | 'register'

const props = withDefaults(defineProps<{ initialMode?: AuthMode }>(), {
  initialMode: 'login',
})
const emit = defineEmits<{ authenticated: [user: AuthUser] }>()

const labels = computed(() => authLabels[locale.value])
const queryClient = useQueryClient()
const mode = ref<AuthMode>(props.initialMode)

const phone = ref('')
const email = ref('')
const password = ref('')
const fullName = ref('')
const role = ref<UserRole>(UserRole.CUSTOMER)
const vehicleType = ref<VehicleType>(VehicleType.EBIKE)
const storeName = ref('')
const storeCity = ref('')
const storeAddress = ref('')
const storeLatitude = ref('')
const storeLongitude = ref('')
const storePhone = ref('')
const storeOpeningHours = ref('')
const storeCuisineType = ref('')
const storeDescription = ref('')

const pending = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const vehicleItems = computed(() => [
  { value: VehicleType.BICYCLE, label: labels.value.vehicleBicycle },
  { value: VehicleType.EBIKE, label: labels.value.vehicleEbike },
  { value: VehicleType.MOTORCYCLE, label: labels.value.vehicleMotorcycle },
])

const roleItems = computed<Array<{ value: UserRole; label: string }>>(() => [
  { value: UserRole.CUSTOMER, label: labels.value.roleCustomer },
  { value: UserRole.MERCHANT, label: labels.value.roleMerchant },
  { value: UserRole.COURIER, label: labels.value.roleCourier },
])

const isMerchant = computed(() => role.value === UserRole.MERCHANT)
const isCourier = computed(() => role.value === UserRole.COURIER)

function resetFeedback(): void {
  errorMessage.value = ''
  successMessage.value = ''
}

async function submitLogin(): Promise<void> {
  if (pending.value) return
  resetFeedback()
  pending.value = true
  try {
    const user = await signInWithPassword(queryClient, {
      phone: phone.value.trim(),
      password: password.value,
    })
    emit('authenticated', user)
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      errorMessage.value = labels.value.loginInvalid
    } else {
      errorMessage.value = labels.value.loginFailed
    }
  } finally {
    pending.value = false
  }
}

function buildRegistrationRequest(): RegisterRequest {
  const request: RegisterRequest = {
    email: email.value.trim() || null,
    password: password.value,
    fullName: fullName.value.trim(),
    phone: phone.value.trim(),
    role: role.value,
  }

  if (isCourier.value) {
    request.vehicleType = vehicleType.value
  }
  if (isMerchant.value) {
    request.storeName = storeName.value.trim()
    request.storeCity = storeCity.value.trim()
    request.storeAddress = storeAddress.value.trim()
    if (storeLatitude.value.trim()) request.storeLatitude = Number(storeLatitude.value)
    if (storeLongitude.value.trim()) request.storeLongitude = Number(storeLongitude.value)
    request.storePhone = storePhone.value.trim()
    request.storeOpeningHours = storeOpeningHours.value.trim()
    request.storeCuisineType = storeCuisineType.value.trim() || null
    request.storeDescription = storeDescription.value.trim() || null
  }
  return request
}

async function submitRegistration(): Promise<void> {
  if (pending.value) return
  resetFeedback()
  pending.value = true
  try {
    const user = await registerAccountAndSignIn(queryClient, buildRegistrationRequest())
    successMessage.value = labels.value.registrationSuccess
    emit('authenticated', user)
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 409) {
      errorMessage.value = labels.value.registrationConflict
    } else {
      errorMessage.value = labels.value.registrationFailed
    }
  } finally {
    pending.value = false
  }
}

function selectRole(nextRole: UserRole): void {
  role.value = nextRole
  resetFeedback()
}

function handleModeChange(next: AuthMode | null): void {
  if (next === 'login' || next === 'register') mode.value = next
  resetFeedback()
}
</script>

<template>
  <section class="qb-auth-panel">
    <header class="qb-page-heading">
      <div>
        <p class="qb-eyebrow">QuickBite</p>
        <h1 class="qb-page-heading__title">{{ labels.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.subtitle }}</p>
      </div>
    </header>

    <div class="qb-card qb-auth-panel__card">
      <Tabs :value="mode" @value-change="handleModeChange">
        <TabsList class="qb-tabs-list" :aria-label="labels.title">
          <TabsTab value="login">{{ labels.signInTab }}</TabsTab>
          <TabsTab value="register">{{ labels.registerTab }}</TabsTab>
          <TabsIndicator class="qb-tabs-indicator" />
        </TabsList>

        <TabsPanel value="login" class="qb-auth-panel__panel">
          <form class="qb-form-stack" @submit.prevent="submitLogin">
            <Field name="login-phone">
              <FieldLabel>{{ labels.phone }}</FieldLabel>
              <Input
                v-model:value="phone"
                name="login-phone"
                type="tel"
                inputmode="tel"
                autocomplete="tel"
                :placeholder="labels.phonePlaceholder"
                maxlength="30"
                required
              />
              <FieldDescription>{{ labels.phoneIdentityHint }}</FieldDescription>
            </Field>

            <Field name="login-password">
              <FieldLabel>{{ labels.password }}</FieldLabel>
              <PasswordInput
                v-model:value="password"
                name="password"
                auto-complete="current-password"
              >
                <PasswordInputControl required />
                <PasswordInputToggle :aria-label="labels.showPassword">
                  <Eye :size="16" aria-hidden="true" />
                </PasswordInputToggle>
              </PasswordInput>
              <FieldDescription>{{ labels.passwordHint }}</FieldDescription>
            </Field>

            <p v-if="errorMessage" class="qb-alert qb-alert--danger" role="alert">
              {{ errorMessage }}
            </p>

            <Button
              type="submit"
              class="qb-button qb-button--primary"
              data-variant="solid"
              :disabled="pending"
            >
              <LoaderCircle
                v-if="pending"
                :size="16"
                class="animate-spin motion-reduce:animate-none"
                aria-hidden="true"
              />
              <LockKeyhole v-else :size="16" aria-hidden="true" />
              <span>{{ pending ? labels.signingIn : labels.signIn }}</span>
            </Button>
          </form>
        </TabsPanel>

        <TabsPanel value="register" class="qb-auth-panel__panel">
          <form class="qb-form-stack" @submit.prevent="submitRegistration">
            <Field name="register-role">
              <FieldLabel>{{ labels.role }}</FieldLabel>
              <div class="qb-role-picker" role="group" :aria-label="labels.role">
                <Button
                  v-for="item in roleItems"
                  :key="item.value"
                  type="button"
                  class="qb-role-option"
                  :data-variant="role === item.value ? 'solid' : 'outline'"
                  :aria-pressed="role === item.value"
                  @click="selectRole(item.value)"
                >
                  {{ item.label }}
                </Button>
              </div>
            </Field>

            <Field name="register-name">
              <FieldLabel>{{ labels.fullName }}</FieldLabel>
              <Input
                v-model:value="fullName"
                name="register-full-name"
                autocomplete="name"
                :placeholder="labels.namePlaceholder"
                maxlength="80"
                required
              />
            </Field>

            <Field name="register-phone">
              <FieldLabel>{{ labels.phone }}</FieldLabel>
              <Input
                v-model:value="phone"
                name="register-phone"
                type="tel"
                inputmode="tel"
                autocomplete="tel"
                :placeholder="labels.phonePlaceholder"
                maxlength="30"
                required
              />
              <FieldDescription>{{ labels.phoneIdentityHint }}</FieldDescription>
            </Field>

            <Field name="register-email">
              <FieldLabel>
                {{ labels.email }}
                <span class="qb-field-hint">{{ labels.optional }}</span>
              </FieldLabel>
              <Input
                v-model:value="email"
                name="register-email"
                type="email"
                autocomplete="email"
                :placeholder="labels.emailPlaceholder"
                maxlength="120"
              />
            </Field>

            <Field v-if="isCourier" name="register-vehicle">
              <FieldLabel>{{ labels.vehicle }}</FieldLabel>
              <Select v-model:value="vehicleType" :items="vehicleItems">
                <SelectTrigger class="qb-select-trigger">
                  <SelectValue />
                  <ChevronDown :size="16" aria-hidden="true" />
                </SelectTrigger>
                <SelectContent class="qb-select-content">
                  <SelectItem
                    v-for="option in vehicleItems"
                    :key="option.value"
                    :value="option.value"
                  >
                    {{ option.label }}
                    <SelectItemIndicator>
                      <Check :size="14" aria-hidden="true" />
                    </SelectItemIndicator>
                  </SelectItem>
                </SelectContent>
              </Select>
            </Field>

            <div v-if="isMerchant" class="qb-store-fields">
              <p class="qb-form-section-title">{{ labels.storeDetails }}</p>
              <Field name="store-name">
                <FieldLabel>{{ labels.storeName }}</FieldLabel>
                <Input v-model:value="storeName" name="store-name" maxlength="120" required />
              </Field>
              <Field name="store-city">
                <FieldLabel>{{ labels.storeCity }}</FieldLabel>
                <Input
                  v-model:value="storeCity"
                  name="store-city"
                  autocomplete="address-level2"
                  maxlength="60"
                  required
                />
              </Field>
              <Field name="store-address" class="qb-store-field--wide">
                <FieldLabel>{{ labels.storeAddress }}</FieldLabel>
                <Input
                  v-model:value="storeAddress"
                  name="store-address"
                  autocomplete="street-address"
                  maxlength="255"
                  required
                />
              </Field>
              <Field name="store-latitude">
                <FieldLabel>{{ labels.storeLatitude }}</FieldLabel>
                <Input
                  v-model:value="storeLatitude"
                  name="store-latitude"
                  type="number"
                  inputmode="decimal"
                  min="-90"
                  max="90"
                  step="0.0000001"
                  required
                />
              </Field>
              <Field name="store-longitude">
                <FieldLabel>{{ labels.storeLongitude }}</FieldLabel>
                <Input
                  v-model:value="storeLongitude"
                  name="store-longitude"
                  type="number"
                  inputmode="decimal"
                  min="-180"
                  max="180"
                  step="0.0000001"
                  required
                />
              </Field>
              <Field name="store-phone">
                <FieldLabel>{{ labels.storePhone }}</FieldLabel>
                <Input
                  v-model:value="storePhone"
                  name="store-phone"
                  type="tel"
                  inputmode="tel"
                  autocomplete="tel"
                  maxlength="30"
                  required
                />
              </Field>
              <Field name="store-opening-hours">
                <FieldLabel>{{ labels.storeOpeningHours }}</FieldLabel>
                <Input
                  v-model:value="storeOpeningHours"
                  name="store-opening-hours"
                  maxlength="80"
                  required
                />
              </Field>
              <Field name="store-cuisine-type">
                <FieldLabel>
                  {{ labels.storeCuisineType }}
                  <span class="qb-field-hint">{{ labels.optional }}</span>
                </FieldLabel>
                <Input v-model:value="storeCuisineType" name="store-cuisine-type" maxlength="60" />
              </Field>
              <Field name="store-description" class="qb-store-field--wide">
                <FieldLabel>
                  {{ labels.storeDescription }}
                  <span class="qb-field-hint">{{ labels.optional }}</span>
                </FieldLabel>
                <textarea
                  v-model="storeDescription"
                  name="store-description"
                  class="qb-textarea"
                  rows="3"
                  maxlength="500"
                />
              </Field>
            </div>

            <Field name="register-password">
              <FieldLabel>{{ labels.password }}</FieldLabel>
              <PasswordInput v-model:value="password" name="password" auto-complete="new-password">
                <PasswordInputControl minlength="8" maxlength="72" required />
                <PasswordInputToggle :aria-label="labels.showPassword">
                  <Eye :size="16" aria-hidden="true" />
                </PasswordInputToggle>
              </PasswordInput>
              <FieldDescription>{{ labels.passwordHint }}</FieldDescription>
            </Field>

            <p v-if="errorMessage" class="qb-alert qb-alert--danger" role="alert">
              {{ errorMessage }}
            </p>
            <p v-if="successMessage" class="qb-alert qb-alert--success" role="status">
              {{ successMessage }}
            </p>

            <Button
              type="submit"
              class="qb-button qb-button--primary"
              data-variant="solid"
              :disabled="pending"
            >
              <LoaderCircle
                v-if="pending"
                :size="16"
                class="animate-spin motion-reduce:animate-none"
                aria-hidden="true"
              />
              <span>{{ pending ? labels.creatingAccount : labels.createAccount }}</span>
            </Button>
          </form>
        </TabsPanel>
      </Tabs>
    </div>
  </section>
</template>

<style scoped>
.qb-auth-panel {
  width: min(100%, 38rem);
  margin-inline: auto;
}

.qb-auth-panel__card {
  overflow: visible;
}

.qb-auth-panel__panel {
  padding-top: 1.25rem;
}

.qb-role-picker {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.4rem;
}

.qb-role-option {
  width: 100%;
  min-width: 0;
}

.qb-store-fields {
  display: grid;
  gap: 1rem;
}

.qb-form-section-title {
  grid-column: 1 / -1;
  margin: 0;
  color: #26352f;
  font-size: 0.875rem;
  font-weight: 700;
}

.qb-store-field--wide {
  grid-column: 1 / -1;
}

.qb-textarea {
  width: 100%;
  min-height: 5rem;
  padding: 0.65rem 0.75rem;
  border: 1px solid #b9c9c0;
  border-radius: var(--ui-radius);
  background: #ffffff;
  color: inherit;
  font: inherit;
  font-size: 0.875rem;
  line-height: 1.5;
  resize: vertical;
}

.qb-textarea:focus-visible {
  outline: 2px solid color-mix(in srgb, var(--ui-primary) 35%, transparent);
  outline-offset: 1px;
  border-color: var(--ui-primary);
}

@media (min-width: 640px) {
  .qb-store-fields {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
