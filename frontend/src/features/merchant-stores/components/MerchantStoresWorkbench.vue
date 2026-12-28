<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import type { MerchantStoreCreateRequest } from '@/shared/api/generated/models'
import { locale } from '@/shared/i18n'
import { QbBadge, QbLoadingPanel, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldLabel } from '@ui-sdk/vue/field'
import { Input } from '@ui-sdk/vue/input'
import { useQueryClient } from '@tanstack/vue-query'
import {
  ClipboardList,
  Clock,
  LoaderCircle,
  MapPin,
  Phone,
  Plus,
  Store,
  UtensilsCrossed,
} from '@lucide/vue'
import { computed, reactive, ref } from 'vue'
import { merchantStoreLabels } from '../labels'
import { createMerchantStoreCommand, useMerchantStoresQuery } from '../queries'

const emit = defineEmits<{
  'open-orders': [storeId: number]
  'open-menu': [storeId: number]
  'sign-in': []
}>()

const labels = computed(() => merchantStoreLabels[locale.value])
const queryClient = useQueryClient()
const storesQuery = useMerchantStoresQuery()
const stores = computed(() => storesQuery.data.value ?? [])
const errorStatus = computed(() => {
  const error = storesQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})

const form = reactive({
  name: '',
  city: '',
  address: '',
  phone: '',
  openingHours: '',
  cuisineType: '',
  description: '',
})
const pending = ref(false)
const formError = ref('')
const successMessage = ref('')

function resetForm(): void {
  form.name = ''
  form.city = ''
  form.address = ''
  form.phone = ''
  form.openingHours = ''
  form.cuisineType = ''
  form.description = ''
}

function formRequest(): MerchantStoreCreateRequest {
  return {
    name: form.name.trim(),
    city: form.city.trim(),
    address: form.address.trim(),
    phone: form.phone.trim(),
    openingHours: form.openingHours.trim(),
    cuisineType: form.cuisineType.trim() || null,
    description: form.description.trim() || null,
  }
}

async function submitCreate(): Promise<void> {
  if (pending.value) return
  formError.value = ''
  successMessage.value = ''

  const request = formRequest()
  if (
    !request.name ||
    !request.city ||
    !request.address ||
    !request.phone ||
    !request.openingHours
  ) {
    formError.value = labels.value.invalidInput
    return
  }

  pending.value = true
  try {
    await createMerchantStoreCommand(queryClient, request)
    resetForm()
    successMessage.value = labels.value.created
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      emit('sign-in')
    } else {
      formError.value = labels.value.createFailed
    }
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <section class="qb-workbench">
    <header class="qb-page-heading">
      <div>
        <p class="qb-eyebrow">{{ labels.title }}</p>
        <h1 class="qb-page-heading__title">{{ labels.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.subtitle }}</p>
      </div>
    </header>

    <div v-if="errorStatus === 401" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.signInRequiredTitle"
        :description="labels.signInRequiredDescription"
        :action-label="labels.signIn"
        @action="emit('sign-in')"
      />
    </div>

    <div v-else-if="errorStatus === 403" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.forbiddenTitle"
        :description="labels.forbiddenDescription"
      />
    </div>

    <div v-else-if="storesQuery.isError.value" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.loadFailedTitle"
        :description="labels.loadFailedDescription"
        :action-label="labels.retry"
        @action="storesQuery.refetch()"
      />
    </div>

    <template v-else>
      <section class="qb-merchant-stores__section">
        <header class="qb-merchant-stores__section-heading">
          <div>
            <h2>{{ labels.listTitle }}</h2>
            <p>{{ labels.listDescription }}</p>
          </div>
        </header>

        <QbLoadingPanel v-if="storesQuery.isPending.value" :message="labels.loading" />

        <div v-else class="qb-merchant-store-grid">
          <article
            v-for="store in stores"
            :key="store.storeId"
            class="qb-card qb-merchant-store-card"
            :data-store-id="store.storeId"
          >
            <header class="qb-merchant-store-card__header">
              <div>
                <p class="qb-merchant-store-card__id">#{{ store.storeId }}</p>
                <h3>{{ store.name }}</h3>
              </div>
              <QbBadge :tone="store.isOpen ? 'success' : 'neutral'">
                {{ store.isOpen ? labels.statusOpen : labels.statusClosed }}
              </QbBadge>
            </header>

            <dl class="qb-merchant-store-card__details">
              <div>
                <dt><MapPin :size="15" aria-hidden="true" /> {{ labels.address }}</dt>
                <dd>{{ store.city }}, {{ store.address }}</dd>
              </div>
              <div>
                <dt><Phone :size="15" aria-hidden="true" /> {{ labels.phone }}</dt>
                <dd>{{ store.phone }}</dd>
              </div>
              <div>
                <dt><Clock :size="15" aria-hidden="true" /> {{ labels.openingHours }}</dt>
                <dd>{{ store.openingHours }}</dd>
              </div>
            </dl>

            <footer class="qb-merchant-store-card__actions">
              <Button type="button" class="qb-button" @click="emit('open-orders', store.storeId)">
                <ClipboardList :size="15" aria-hidden="true" />
                <span>{{ labels.openOrders }}</span>
              </Button>
              <Button type="button" class="qb-button" @click="emit('open-menu', store.storeId)">
                <UtensilsCrossed :size="15" aria-hidden="true" />
                <span>{{ labels.openMenu }}</span>
              </Button>
            </footer>
          </article>
        </div>
      </section>

      <section class="qb-card qb-merchant-store-form">
        <header class="qb-merchant-store-form__heading">
          <div>
            <h2><Store :size="18" aria-hidden="true" /> {{ labels.createTitle }}</h2>
            <p>{{ labels.createDescription }}</p>
          </div>
        </header>

        <form class="qb-merchant-store-form__grid" @submit.prevent="submitCreate">
          <Field name="store-create-name">
            <FieldLabel>{{ labels.name }}</FieldLabel>
            <Input
              v-model:value="form.name"
              :placeholder="labels.namePlaceholder"
              maxlength="120"
              required
            />
          </Field>
          <Field name="store-create-city">
            <FieldLabel>{{ labels.city }}</FieldLabel>
            <Input v-model:value="form.city" maxlength="60" required />
          </Field>
          <Field name="store-create-address" class="qb-merchant-store-form__wide">
            <FieldLabel>{{ labels.address }}</FieldLabel>
            <Input v-model:value="form.address" maxlength="255" required />
          </Field>
          <Field name="store-create-phone">
            <FieldLabel>{{ labels.phone }}</FieldLabel>
            <Input v-model:value="form.phone" type="tel" inputmode="tel" maxlength="30" required />
          </Field>
          <Field name="store-create-hours">
            <FieldLabel>{{ labels.openingHours }}</FieldLabel>
            <Input v-model:value="form.openingHours" maxlength="80" required />
          </Field>
          <Field name="store-create-cuisine">
            <FieldLabel>
              {{ labels.cuisineType }}
              <span class="qb-field-hint">{{ labels.optional }}</span>
            </FieldLabel>
            <Input v-model:value="form.cuisineType" maxlength="60" />
          </Field>
          <Field name="store-create-description" class="qb-merchant-store-form__wide">
            <FieldLabel>
              {{ labels.description }}
              <span class="qb-field-hint">{{ labels.optional }}</span>
            </FieldLabel>
            <textarea v-model="form.description" class="qb-textarea" rows="3" maxlength="500" />
          </Field>

          <p
            v-if="formError"
            class="qb-alert qb-alert--danger qb-merchant-store-form__wide"
            role="alert"
          >
            {{ formError }}
          </p>
          <p
            v-if="successMessage"
            class="qb-alert qb-alert--success qb-merchant-store-form__wide"
            role="status"
          >
            {{ successMessage }}
          </p>

          <Button
            type="submit"
            class="qb-button qb-button--primary qb-merchant-store-form__submit"
            data-variant="solid"
            :disabled="pending"
          >
            <LoaderCircle
              v-if="pending"
              :size="16"
              class="animate-spin motion-reduce:animate-none"
              aria-hidden="true"
            />
            <Plus v-else :size="16" aria-hidden="true" />
            <span>{{ pending ? labels.creating : labels.create }}</span>
          </Button>
        </form>
      </section>
    </template>
  </section>
</template>

<style scoped>
.qb-merchant-stores__section {
  margin-top: 1.5rem;
}

.qb-merchant-stores__section-heading h2,
.qb-merchant-store-form__heading h2 {
  margin: 0;
  color: #26352f;
  font-size: 1.125rem;
}

.qb-merchant-stores__section-heading p,
.qb-merchant-store-form__heading p {
  margin: 0.35rem 0 0;
  color: #66766e;
  font-size: 0.875rem;
}

.qb-merchant-store-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(18rem, 1fr));
  gap: 1rem;
  margin-top: 1rem;
}

.qb-merchant-store-card {
  display: grid;
  gap: 1rem;
  padding: 1rem;
}

.qb-merchant-store-card__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
}

.qb-merchant-store-card__header h3 {
  margin: 0.2rem 0 0;
  font-size: 1rem;
}

.qb-merchant-store-card__id {
  margin: 0;
  color: #74847c;
  font-size: 0.75rem;
  font-weight: 700;
}

.qb-merchant-store-card__details {
  display: grid;
  gap: 0.65rem;
  margin: 0;
}

.qb-merchant-store-card__details div {
  display: grid;
  gap: 0.15rem;
}

.qb-merchant-store-card__details dt {
  display: flex;
  align-items: center;
  gap: 0.35rem;
  color: #66766e;
  font-size: 0.75rem;
  font-weight: 700;
}

.qb-merchant-store-card__details dd {
  margin: 0;
  color: #26352f;
  font-size: 0.875rem;
}

.qb-merchant-store-card__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.qb-merchant-store-card__actions .qb-button,
.qb-merchant-store-form__submit {
  text-decoration: none;
}

.qb-merchant-store-form {
  margin-top: 2rem;
  padding: 1.25rem;
}

.qb-merchant-store-form__heading h2 {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.qb-merchant-store-form__grid {
  display: grid;
  gap: 1rem;
  margin-top: 1.25rem;
}

.qb-merchant-store-form__wide {
  grid-column: 1 / -1;
}

.qb-merchant-store-form__submit {
  justify-self: start;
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

@media (min-width: 720px) {
  .qb-merchant-store-form__grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
