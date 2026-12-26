<script setup lang="ts">
import { locale, t } from '@/shared/i18n'
import { QbBadge, type BadgeTone } from '@/shared/ui'
import { RefreshCw } from '@lucide/vue'
import { Button } from '@ui-sdk/vue/button'
import { computed, onMounted, ref } from 'vue'

type HealthState = 'checking' | 'online' | 'offline'

interface HealthResponse {
  code: number
  data: {
    status: string
    database: string
  }
}

const healthState = ref<HealthState>('checking')
const checkedAt = ref<Date | null>(null)

const stack = computed(() => [
  { label: t.value.backend, value: t.value.backendValue },
  { label: t.value.frontend, value: t.value.frontendValue },
  { label: t.value.database, value: t.value.databaseValue },
])

const statusLabel = computed(() => t.value[healthState.value])

const statusTone = computed<BadgeTone>(() => {
  const tones: Record<HealthState, BadgeTone> = {
    checking: 'warning',
    online: 'success',
    offline: 'danger',
  }
  return tones[healthState.value]
})

const formattedTime = computed(() => {
  if (!checkedAt.value) return '-'
  return new Intl.DateTimeFormat(locale.value === 'zh' ? 'zh-CN' : 'en-US', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).format(checkedAt.value)
})

async function checkHealth(): Promise<void> {
  healthState.value = 'checking'
  try {
    const response = await fetch('/api/health', {
      headers: { Accept: 'application/json' },
    })
    if (!response.ok) throw new Error(`Health request failed: ${response.status}`)

    const payload = (await response.json()) as HealthResponse
    const healthy =
      payload.code === 0 && payload.data.status === 'UP' && payload.data.database === 'UP'

    healthState.value = healthy ? 'online' : 'offline'
  } catch {
    healthState.value = 'offline'
  } finally {
    checkedAt.value = new Date()
  }
}

onMounted(checkHealth)
</script>

<template>
  <div class="qb-page">
    <section class="border-b border-[#bfd0c7] pb-8">
      <p class="text-xs font-bold uppercase tracking-[0.14em] text-[#1f7a5c]">
        {{ t.foundation }}
      </p>
      <h1 class="mt-2 text-3xl font-semibold tracking-tight sm:text-4xl">
        {{ t.title }}
      </h1>
      <p class="mt-2 max-w-xl text-sm leading-6 text-[#4e6258]">
        {{ t.subtitle }}
      </p>
    </section>

    <section class="grid gap-3 py-8 md:grid-cols-3" :aria-label="t.foundation">
      <article
        v-for="item in stack"
        :key="item.label"
        class="rounded-md border border-[#c8d5cc] bg-[#fbfcfa] p-4"
      >
        <div class="flex items-center justify-between gap-3">
          <p class="text-xs font-bold uppercase tracking-[0.1em] text-[#5a6f64]">
            {{ item.label }}
          </p>
          <span class="text-xs font-medium text-[#1f7a5c]">{{ t.configured }}</span>
        </div>
        <p class="mt-3 text-sm font-semibold leading-5 text-[#14211c]">
          {{ item.value }}
        </p>
      </article>
    </section>

    <section class="border-y border-[#bfd0c7] py-5">
      <div class="flex flex-col gap-5 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h2 class="text-base font-semibold">{{ t.runtimeTitle }}</h2>
          <p class="mt-1 max-w-xl text-sm leading-6 text-[#52675c]">
            {{ t.runtimeHint }}
          </p>
        </div>

        <div class="flex flex-wrap items-center gap-3">
          <div
            class="inline-flex items-center gap-2 text-sm font-medium"
            role="status"
            aria-live="polite"
          >
            <QbBadge :tone="statusTone">{{ statusLabel }}</QbBadge>
          </div>

          <Button
            type="button"
            class="inline-flex items-center gap-2"
            data-variant="solid"
            :disabled="healthState === 'checking'"
            @click="checkHealth"
          >
            <RefreshCw
              :size="15"
              :stroke-width="2.2"
              :class="healthState === 'checking' ? 'animate-spin motion-reduce:animate-none' : ''"
              aria-hidden="true"
            />
            <span>{{ t.recheck }}</span>
          </Button>
        </div>
      </div>

      <p class="mt-4 text-xs text-[#65786e]">{{ t.lastChecked }}: {{ formattedTime }}</p>
    </section>
  </div>
</template>
