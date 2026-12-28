<script setup lang="ts">
import type { QbStoreSelectorEmits, QbStoreSelectorProps } from './types'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldLabel } from '@ui-sdk/vue/field'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectItemIndicator,
  SelectTrigger,
  SelectValue,
} from '@ui-sdk/vue/select'
import { Check, ChevronDown, RefreshCw, Store } from '@lucide/vue'
import { computed } from 'vue'

const props = defineProps<QbStoreSelectorProps>()
const emit = defineEmits<QbStoreSelectorEmits>()

const storeItems = computed(() =>
  props.stores.map((store) => ({
    value: String(store.storeId),
    label: store.name,
  })),
)

const selectedValue = computed({
  get: () => (props.storeId === null ? '' : String(props.storeId)),
  set: (value: string) => {
    const nextStoreId = Number(value)
    if (Number.isInteger(nextStoreId) && nextStoreId > 0) {
      emit('update:storeId', nextStoreId)
    }
  },
})

const placeholder = computed(() => {
  if (props.loading) return props.loadingPlaceholder
  if (props.stores.length === 0) return props.emptyPlaceholder
  return props.placeholder
})
</script>

<template>
  <section class="qb-store-selector qb-card" :aria-label="props.label">
    <Field class="qb-store-selector__field" name="merchant-store-selector">
      <FieldLabel>{{ props.label }}</FieldLabel>
      <Select
        v-model:value="selectedValue"
        :items="storeItems"
        :placeholder="placeholder"
        :disabled="props.loading || props.stores.length === 0"
      >
        <SelectTrigger class="qb-select-trigger" data-store-selector>
          <SelectValue />
          <ChevronDown :size="16" aria-hidden="true" />
        </SelectTrigger>
        <SelectContent class="qb-select-content">
          <SelectItem
            v-for="store in props.stores"
            :key="store.storeId"
            :value="String(store.storeId)"
          >
            {{ store.name }}
            <SelectItemIndicator>
              <Check :size="14" aria-hidden="true" />
            </SelectItemIndicator>
          </SelectItem>
        </SelectContent>
      </Select>
    </Field>

    <div class="qb-store-selector__actions">
      <Button
        type="button"
        class="qb-button"
        :disabled="props.storeId === null || props.refreshing"
        @click="emit('refresh')"
      >
        <RefreshCw
          :size="16"
          :class="props.refreshing ? 'animate-spin motion-reduce:animate-none' : ''"
          aria-hidden="true"
        />
        <span>{{ props.refreshLabel }}</span>
      </Button>
      <Button type="button" class="qb-button" @click="emit('manageStores')">
        <Store :size="16" aria-hidden="true" />
        <span>{{ props.manageLabel }}</span>
      </Button>
    </div>
  </section>
</template>

<style scoped>
.qb-store-selector {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 1rem;
  margin-block: 1.5rem;
}

.qb-store-selector__field {
  flex: 1 1 22rem;
  max-width: 34rem;
}

.qb-store-selector__actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

@media (max-width: 639px) {
  .qb-store-selector {
    align-items: stretch;
    flex-direction: column;
  }

  .qb-store-selector__field {
    flex: 0 0 auto;
    width: 100%;
    max-width: none;
  }

  .qb-store-selector__actions {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
