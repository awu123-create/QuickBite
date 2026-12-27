<script setup lang="ts">
import type { QbLoadingPanelProps } from './types'
import { LoaderCircle } from '@lucide/vue'

const props = withDefaults(defineProps<QbLoadingPanelProps>(), {
  card: true,
})
</script>

<template>
  <div class="qb-loading-panel" :class="{ 'qb-card': props.card }" role="status" aria-live="polite">
    <LoaderCircle :size="18" class="animate-spin motion-reduce:animate-none" aria-hidden="true" />
    <span>{{ props.message }}</span>
  </div>
</template>

<style scoped>
.qb-loading-panel {
  display: flex;
  align-items: center;
  gap: 0.7rem;
  color: #52675c;
  font-size: 0.85rem;
}
</style>
