<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RefreshCw } from '@lucide/vue'
import { messages, type Locale } from '@/shared/i18n/messages'

type HealthState = 'checking' | 'online' | 'offline'

interface HealthResponse {
  code: number
  data: {
    status: string
    database: string
  }
}

const locale = ref<Locale>('en')
const healthState = ref<HealthState>('checking')
const checkedAt = ref<Date | null>(null)

const t = computed(() => messages[locale.value])

const stack = computed(() => [
  { label: t.value.backend, value: t.value.backendValue },
  { label: t.value.frontend, value: t.value.frontendValue },
  { label: t.value.database, value: t.value.databaseValue },
])

const statusLabel = computed(() => {
  const labels: Record<HealthState, string> = {
    checking: t.value.checking,
    online: t.value.online,
    offline: t.value.offline,
  }
  return labels[healthState.value]
})

const statusDotClass = computed(() => {
  if (healthState.value === 'online') return 'bg-[#1f7a5c]'
  if (healthState.value === 'offline') return 'bg-[#c74a2c]'
  return 'bg-[#d18a20]'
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
  <div class="min-h-screen bg-[#f2f5f1] text-[#14211c]">
    <header class="border-b border-[#c8d5cc] bg-[#fbfcfa]">
      <div class="mx-auto flex h-16 max-w-5xl items-center justify-between px-5">
        <div class="flex items-center gap-3">
          <span
            class="grid h-8 w-8 place-items-center rounded-md bg-[#1f7a5c] text-xs font-extrabold tracking-wide text-white"
            aria-hidden="true"
          >
            QB
          </span>
          <span class="text-base font-semibold tracking-tight">QuickBite</span>
          <span
            class="hidden rounded border border-[#bfd0c7] px-2 py-0.5 text-xs font-medium text-[#52675c] sm:inline"
          >
            {{ t.workspace }}
          </span>
        </div>

        <div
          class="flex items-center rounded-md border border-[#b9c9c0] bg-white p-0.5 text-xs font-semibold"
          role="group"
          :aria-label="t.language"
        >
          <button
            type="button"
            class="rounded px-2.5 py-1 transition-colors"
            :class="
              locale === 'en' ? 'bg-[#1f7a5c] text-white' : 'text-[#496056] hover:bg-[#edf2ee]'
            "
            :aria-pressed="locale === 'en'"
            @click="locale = 'en'"
          >
            EN
          </button>
          <button
            type="button"
            class="rounded px-2.5 py-1 transition-colors"
            :class="
              locale === 'zh' ? 'bg-[#1f7a5c] text-white' : 'text-[#496056] hover:bg-[#edf2ee]'
            "
            :aria-pressed="locale === 'zh'"
            @click="locale = 'zh'"
          >
            中文
          </button>
        </div>
      </div>
    </header>

    <main class="mx-auto max-w-5xl px-5 py-10 sm:py-12">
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

      <section class="grid gap-3 py-8 md:grid-cols-3">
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
              <span
                class="h-2.5 w-2.5 rounded-full"
                :class="[
                  statusDotClass,
                  healthState === 'checking' ? 'animate-pulse motion-reduce:animate-none' : '',
                ]"
                aria-hidden="true"
              />
              <span>{{ statusLabel }}</span>
            </div>

            <button
              type="button"
              class="inline-flex items-center gap-2 rounded-md border border-[#1a5f49] bg-[#1f7a5c] px-3 py-2 text-sm font-semibold text-white transition-colors hover:bg-[#186349] disabled:opacity-70"
              :disabled="healthState === 'checking'"
              @click="checkHealth"
            >
              <RefreshCw
                :size="15"
                :stroke-width="2.2"
                :class="healthState === 'checking' ? 'animate-spin motion-reduce:animate-none' : ''"
                aria-hidden="true"
              />
              {{ t.recheck }}
            </button>
          </div>
        </div>

        <p class="mt-4 text-xs text-[#65786e]">{{ t.lastChecked }}: {{ formattedTime }}</p>
      </section>
    </main>
  </div>
</template>
