<script setup lang="ts">
import type { BadgeTone, QbBadgeProps } from './types'

const props = withDefaults(defineProps<QbBadgeProps>(), {
  tone: 'neutral',
})

const toneClasses: Record<BadgeTone, string> = {
  neutral: 'qb-badge--neutral',
  info: 'qb-badge--info',
  success: 'qb-badge--success',
  warning: 'qb-badge--warning',
  danger: 'qb-badge--danger',
}
</script>

<template>
  <span class="qb-badge" :class="toneClasses[props.tone]" :data-tone="props.tone">
    <slot />
  </span>
</template>
