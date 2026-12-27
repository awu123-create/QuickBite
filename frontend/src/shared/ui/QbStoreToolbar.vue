<script setup lang="ts">
import type { QbStoreToolbarEmits, QbStoreToolbarProps } from './types'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldLabel } from '@ui-sdk/vue/field'
import { Input } from '@ui-sdk/vue/input'
import { RefreshCw, Store } from '@lucide/vue'
import { ref, watch } from 'vue'

const props = defineProps<QbStoreToolbarProps>()
const emit = defineEmits<QbStoreToolbarEmits>()

const storeInput = ref(props.storeId?.toString() ?? '')
const inputError = ref('')

watch(
  () => props.storeId,
  (storeId) => {
    storeInput.value = storeId?.toString() ?? ''
    inputError.value = ''
  },
)

function submit(): void {
  const parsed = Number(storeInput.value)
  if (!Number.isInteger(parsed) || parsed <= 0) {
    inputError.value = props.invalidMessage
    return
  }
  inputError.value = ''
  emit('openStore', parsed)
}
</script>

<template>
  <section class="qb-toolbar qb-card" :aria-label="props.label">
    <form class="qb-toolbar__form" @submit.prevent="submit">
      <Field :name="props.inputName" :invalid="inputError ? true : undefined">
        <FieldLabel>{{ props.label }}</FieldLabel>
        <div class="qb-toolbar__control">
          <Input
            v-model:value="storeInput"
            type="number"
            min="1"
            step="1"
            inputmode="numeric"
            :placeholder="props.placeholder"
          />
          <Button type="submit" class="qb-button qb-button--primary" data-variant="solid">
            <Store :size="16" aria-hidden="true" />
            <span>{{ props.applyLabel }}</span>
          </Button>
        </div>
        <p v-if="inputError" class="qb-field-error" role="alert">{{ inputError }}</p>
      </Field>
    </form>

    <Button
      type="button"
      class="qb-button qb-toolbar__refresh"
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
  </section>
</template>

<style scoped>
.qb-toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 1rem;
  margin-block: 1.5rem;
}

.qb-toolbar__form {
  flex: 1 1 22rem;
  max-width: 34rem;
}

.qb-toolbar__control {
  display: flex;
  align-items: stretch;
  gap: 0.5rem;
}

.qb-toolbar__control > :first-child {
  flex: 1 1 auto;
  min-width: 0;
}

@media (max-width: 639px) {
  .qb-toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .qb-toolbar__control {
    align-items: stretch;
    flex-direction: column;
  }

  .qb-toolbar__form {
    flex: 0 0 auto;
    width: 100%;
    max-width: none;
  }

  .qb-toolbar__refresh {
    width: 100%;
  }
}
</style>
