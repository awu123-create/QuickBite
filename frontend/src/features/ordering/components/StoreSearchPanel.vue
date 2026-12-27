<script setup lang="ts">
import { formatMoney } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldLabel } from '@ui-sdk/vue/field'
import { Input } from '@ui-sdk/vue/input'
import { ArrowRight, Clock, LoaderCircle, MapPin, Search, Store } from '@lucide/vue'
import { computed, ref, watch } from 'vue'
import { orderingLabels } from '../labels'
import { useStoreSearchQuery } from '../queries'

const props = defineProps<{
  city: string
  keyword: string
}>()

const emit = defineEmits<{
  search: [city: string, keyword: string]
  clear: []
  'open-store': [storeId: number]
}>()

const labels = computed(() => orderingLabels[locale.value])
const cityDraft = ref(props.city)
const keywordDraft = ref(props.keyword)
const city = computed(() => props.city)
const keyword = computed(() => props.keyword)
const storesQuery = useStoreSearchQuery(city, keyword)
const stores = computed(() => storesQuery.data.value ?? [])

watch(
  () => props.city,
  (value) => {
    cityDraft.value = value
  },
)

watch(
  () => props.keyword,
  (value) => {
    keywordDraft.value = value
  },
)

function submitSearch(): void {
  emit('search', cityDraft.value.trim(), keywordDraft.value.trim())
}

function clearSearch(): void {
  cityDraft.value = ''
  keywordDraft.value = ''
  emit('clear')
}
</script>

<template>
  <section class="qb-page qb-store-search">
    <header class="qb-page-heading qb-store-search__heading">
      <div>
        <p class="qb-eyebrow">{{ labels.search.eyebrow }}</p>
        <h1 class="qb-page-heading__title">{{ labels.search.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.search.subtitle }}</p>
      </div>
    </header>

    <form class="qb-store-search__form qb-card" @submit.prevent="submitSearch">
      <Field name="store-search-city">
        <FieldLabel>{{ labels.search.city }}</FieldLabel>
        <Input
          v-model:value="cityDraft"
          name="store-search-city"
          maxlength="60"
          :placeholder="labels.search.cityPlaceholder"
        />
      </Field>
      <Field name="store-search-keyword">
        <FieldLabel>{{ labels.search.keyword }}</FieldLabel>
        <Input
          v-model:value="keywordDraft"
          name="store-search-keyword"
          maxlength="80"
          :placeholder="labels.search.keywordPlaceholder"
        />
      </Field>
      <div class="qb-store-search__actions">
        <Button
          type="submit"
          class="qb-button qb-button--primary"
          data-variant="solid"
          :disabled="storesQuery.isFetching.value"
        >
          <LoaderCircle
            v-if="storesQuery.isFetching.value"
            :size="16"
            class="animate-spin motion-reduce:animate-none"
            aria-hidden="true"
          />
          <Search v-else :size="16" aria-hidden="true" />
          <span>{{ labels.search.search }}</span>
        </Button>
        <Button type="button" class="qb-button" @click="clearSearch">
          {{ labels.search.clear }}
        </Button>
      </div>
      <p class="qb-note qb-store-search__hint">{{ labels.search.filterHint }}</p>
    </form>

    <div v-if="storesQuery.isPending.value" class="qb-card qb-store-search__loading" role="status">
      <LoaderCircle :size="18" class="animate-spin motion-reduce:animate-none" aria-hidden="true" />
      <span>{{ labels.common.loading }}</span>
    </div>

    <div v-else-if="storesQuery.isError.value" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.common.loadFailedTitle"
        :description="labels.common.loadFailedDescription"
        :action-label="labels.common.retry"
        @action="storesQuery.refetch()"
      />
    </div>

    <div v-else-if="stores.length === 0" class="qb-inline-state">
      <QbState
        kind="empty"
        :title="labels.search.emptyTitle"
        :description="labels.search.emptyDescription"
      />
    </div>

    <template v-else>
      <div class="qb-store-search__results-heading">
        <h2>{{ labels.search.results }}</h2>
        <span>{{ stores.length }}</span>
      </div>

      <div class="qb-store-search__grid">
        <article
          v-for="store in stores"
          :key="store.storeId"
          class="qb-card qb-store-card"
          :data-store-id="store.storeId"
        >
          <header class="qb-store-card__header">
            <div class="qb-store-card__identity">
              <span class="qb-store-card__icon" aria-hidden="true">
                <Store :size="19" />
              </span>
              <div>
                <h3>{{ store.name }}</h3>
                <p v-if="store.cuisineType">{{ store.cuisineType }}</p>
              </div>
            </div>
            <QbBadge :tone="store.isOpen ? 'success' : 'neutral'">
              {{ store.isOpen ? labels.search.open : labels.search.closed }}
            </QbBadge>
          </header>

          <p v-if="store.description" class="qb-store-card__description">
            {{ store.description }}
          </p>

          <dl class="qb-store-card__meta">
            <div>
              <dt><MapPin :size="14" aria-hidden="true" /> {{ labels.search.city }}</dt>
              <dd>{{ store.address }}, {{ store.city }}</dd>
            </div>
            <div>
              <dt><Clock :size="14" aria-hidden="true" /> {{ labels.search.open }}</dt>
              <dd>{{ store.openingHours }}</dd>
            </div>
          </dl>

          <div v-if="store.matchingItems.length > 0" class="qb-store-card__matches">
            <p>{{ labels.search.matchingDishes }}</p>
            <ul>
              <li v-for="item in store.matchingItems" :key="item.itemId">
                <span>{{ item.name }}</span>
                <strong>{{ formatMoney(item.price, locale) }}</strong>
              </li>
            </ul>
          </div>

          <footer class="qb-store-card__footer">
            <Button
              type="button"
              class="qb-button qb-button--primary"
              data-variant="solid"
              @click="emit('open-store', store.storeId)"
            >
              <span>{{ labels.search.viewMenu }}</span>
              <ArrowRight :size="16" aria-hidden="true" />
            </Button>
          </footer>
        </article>
      </div>
    </template>
  </section>
</template>

<style scoped>
.qb-store-search {
  display: grid;
  gap: 1rem;
}

.qb-store-search__heading {
  margin: 0;
}

.qb-store-search__form {
  display: grid;
  grid-template-columns: minmax(0, 0.8fr) minmax(0, 1.2fr) auto;
  align-items: end;
  gap: 0.85rem;
}

.qb-store-search__actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  padding-bottom: 0.05rem;
}

.qb-store-search__hint {
  grid-column: 1 / -1;
}

.qb-store-search__loading {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  color: #52675c;
  font-size: 0.875rem;
}

.qb-store-search__results-heading {
  display: flex;
  align-items: center;
  gap: 0.55rem;
}

.qb-store-search__results-heading h2 {
  margin: 0;
  font-size: 1rem;
}

.qb-store-search__results-heading span {
  display: inline-grid;
  place-items: center;
  min-width: 1.5rem;
  height: 1.5rem;
  border-radius: 999px;
  background: #e1eee7;
  color: #17563f;
  font-size: 0.75rem;
  font-weight: 700;
}

.qb-store-search__grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 21rem), 1fr));
  gap: 1rem;
}

.qb-store-card {
  display: flex;
  flex-direction: column;
  gap: 0.95rem;
  min-width: 0;
}

.qb-store-card__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
}

.qb-store-card__identity {
  display: flex;
  align-items: flex-start;
  gap: 0.7rem;
  min-width: 0;
}

.qb-store-card__icon {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 2.35rem;
  height: 2.35rem;
  border-radius: var(--ui-radius);
  background: #e4efe8;
  color: #17563f;
}

.qb-store-card h3 {
  margin: 0;
  font-size: 1rem;
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.qb-store-card__identity p {
  margin: 0.18rem 0 0;
  color: #65786e;
  font-size: 0.76rem;
  font-weight: 600;
}

.qb-store-card__description {
  margin: 0;
  color: #52675c;
  font-size: 0.82rem;
  line-height: 1.6;
}

.qb-store-card__meta {
  display: grid;
  gap: 0.55rem;
  margin: 0;
}

.qb-store-card__meta div {
  display: grid;
  gap: 0.18rem;
}

.qb-store-card__meta dt {
  display: flex;
  align-items: center;
  gap: 0.3rem;
  color: #65786e;
  font-size: 0.7rem;
  font-weight: 600;
}

.qb-store-card__meta dd {
  margin: 0;
  color: #35483f;
  font-size: 0.82rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.qb-store-card__matches {
  padding-top: 0.75rem;
  border-top: 1px solid var(--ui-border);
}

.qb-store-card__matches > p {
  margin: 0 0 0.45rem;
  color: #65786e;
  font-size: 0.72rem;
  font-weight: 650;
}

.qb-store-card__matches ul {
  display: grid;
  gap: 0.35rem;
  padding: 0;
  margin: 0;
  list-style: none;
}

.qb-store-card__matches li {
  display: flex;
  justify-content: space-between;
  gap: 0.75rem;
  color: #35483f;
  font-size: 0.8rem;
}

.qb-store-card__matches strong {
  flex: 0 0 auto;
  font-variant-numeric: tabular-nums;
}

.qb-store-card__footer {
  display: flex;
  justify-content: flex-end;
  margin-top: auto;
}

@media (max-width: 767px) {
  .qb-store-search__form {
    grid-template-columns: 1fr;
  }

  .qb-store-search__actions {
    flex-wrap: wrap;
  }

  .qb-store-card__footer .qb-button {
    width: 100%;
  }
}
</style>
