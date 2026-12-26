<script setup lang="ts">
import { Button } from '@ui-sdk/vue/button'
import { computed } from 'vue'
import type { QbStateEmits, QbStateProps } from './types'

const props = defineProps<QbStateProps>()
const emit = defineEmits<QbStateEmits>()

const stateRole = computed(() => (props.kind === 'empty' ? 'status' : 'alert'))

function handleAction(): void {
  emit('action')
}
</script>

<template>
  <section class="qb-state" :data-kind="props.kind" :role="stateRole">
    <h2 class="qb-state__title">{{ props.title }}</h2>
    <p v-if="props.description" class="qb-state__description">{{ props.description }}</p>
    <Button
      v-if="props.actionLabel"
      class="qb-state__action"
      type="button"
      data-variant="solid"
      @click="handleAction"
    >
      {{ props.actionLabel }}
    </Button>
  </section>
</template>
