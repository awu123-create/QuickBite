<script setup lang="ts">
import type { TrackingSnapshot } from '@/shared/api/generated/models'
import { orderStatusLabel } from '@/shared/domain/orderStatus'
import { formatDateTime } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge } from '@/shared/ui'
import { MapPin, Navigation, Package, Store } from '@lucide/vue'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { trackingLabels } from '../labels'
import {
  DELIVERY_ANCHOR,
  ROUTE_POINTS,
  STORE_ANCHOR,
  pointAlongPolyline,
  simulatedCourierProgress,
  svgPointStyle,
} from '../svgRoute'

const props = defineProps<{ snapshot: TrackingSnapshot }>()

const labels = computed(() => trackingLabels[locale.value])
const now = ref(Date.now())
let clock: ReturnType<typeof setInterval> | null = null

const routePolylinePoints = ROUTE_POINTS.map((point) => `${point.x},${point.y}`).join(' ')
const storeStyle = svgPointStyle(STORE_ANCHOR)
const deliveryStyle = svgPointStyle(DELIVERY_ANCHOR)

const courierProgress = computed(() =>
  simulatedCourierProgress({
    status: props.snapshot.status,
    assignedAt: props.snapshot.assignedAt,
    pickedUpAt: props.snapshot.pickedUpAt,
    nowMs: now.value,
  }),
)

const courierPosition = computed(() => {
  if (courierProgress.value === null) return null
  return pointAlongPolyline(ROUTE_POINTS, courierProgress.value)
})

const courierStyle = computed(() =>
  courierPosition.value === null ? undefined : svgPointStyle(courierPosition.value),
)

onMounted(() => {
  clock = setInterval(() => {
    now.value = Date.now()
  }, 30_000)
})

onBeforeUnmount(() => {
  if (clock) clearInterval(clock)
})
</script>

<template>
  <section class="qb-map-card qb-card" :aria-label="labels.mapTitle">
    <header class="qb-map-card__header">
      <div>
        <p class="qb-eyebrow">{{ labels.mapTitle }}</p>
        <h2>{{ snapshot.storeName }}</h2>
      </div>
      <QbBadge tone="info">
        <Navigation :size="13" aria-hidden="true" />
        {{ orderStatusLabel(snapshot.status, locale) }}
      </QbBadge>
    </header>

    <div class="qb-map">
      <svg class="qb-map__canvas" viewBox="0 0 640 360" role="img" :aria-label="labels.mapTitle">
        <title>{{ labels.mapTitle }}</title>
        <rect width="640" height="360" fill="#edf3ee" />

        <g class="qb-map__blocks">
          <rect x="20" y="22" width="126" height="82" rx="10" />
          <rect x="166" y="20" width="116" height="92" rx="10" />
          <rect x="302" y="28" width="102" height="74" rx="10" />
          <rect x="463" y="18" width="154" height="84" rx="10" />
          <rect x="22" y="132" width="118" height="88" rx="10" />
          <rect x="232" y="126" width="102" height="66" rx="10" />
          <rect x="484" y="128" width="132" height="86" rx="10" />
          <rect x="20" y="252" width="108" height="82" rx="10" />
          <rect x="176" y="274" width="126" height="64" rx="10" />
          <rect x="430" y="252" width="184" height="82" rx="10" />
        </g>

        <rect class="qb-map__park" x="318" y="122" width="124" height="94" rx="18" />

        <g class="qb-map__roads">
          <path d="M0 118 C112 106 192 132 302 116 S514 104 640 126" />
          <path d="M0 244 C138 226 224 254 350 238 S524 222 640 242" />
          <path d="M156 0 C174 104 152 224 178 360" />
          <path d="M464 0 C444 112 476 234 452 360" />
        </g>

        <g class="qb-map__road-centers">
          <path d="M0 118 C112 106 192 132 302 116 S514 104 640 126" />
          <path d="M156 0 C174 104 152 224 178 360" />
          <path d="M464 0 C444 112 476 234 452 360" />
        </g>

        <polyline class="qb-map__route-shadow" :points="routePolylinePoints" />
        <polyline class="qb-map__route" :points="routePolylinePoints" />
      </svg>

      <span
        class="qb-map-marker qb-map-marker--store"
        :style="storeStyle"
        :aria-label="labels.storeLocation"
      >
        <Store :size="16" aria-hidden="true" />
      </span>
      <span
        class="qb-map-marker qb-map-marker--destination"
        :style="deliveryStyle"
        :aria-label="labels.deliveryLocation"
      >
        <MapPin :size="16" aria-hidden="true" />
      </span>
      <span
        v-if="courierStyle"
        class="qb-map-marker qb-map-marker--courier"
        :style="courierStyle"
        :aria-label="labels.courierRoutePosition"
      >
        <Package :size="15" aria-hidden="true" />
      </span>

      <div class="qb-map__legend" aria-hidden="true">
        <span
          ><i class="qb-map__legend-dot qb-map__legend-dot--store" />{{
            labels.storeLocation
          }}</span
        >
        <span
          ><i class="qb-map__legend-dot qb-map__legend-dot--delivery" />{{
            labels.deliveryLocation
          }}</span
        >
      </div>
    </div>

    <p v-if="snapshot.assignedAt" class="qb-note">{{ labels.mapApproximate }}</p>

    <dl class="qb-map-route">
      <div>
        <dt>{{ labels.storeLocation }}</dt>
        <dd>
          <strong>{{ snapshot.storeName }}</strong>
          <span>{{ snapshot.storeAddress }}, {{ snapshot.storeCity }}</span>
        </dd>
      </div>
      <div>
        <dt>{{ labels.deliveryLocation }}</dt>
        <dd>
          <strong>{{ snapshot.deliveryAddress }}</strong>
        </dd>
      </div>
    </dl>

    <dl class="qb-map-timestamps">
      <div>
        <dt>{{ labels.assignedAt }}</dt>
        <dd>{{ formatDateTime(snapshot.assignedAt, locale) }}</dd>
      </div>
      <div>
        <dt>{{ labels.pickedUpAt }}</dt>
        <dd>{{ formatDateTime(snapshot.pickedUpAt, locale) }}</dd>
      </div>
      <div>
        <dt>{{ labels.deliveredAt }}</dt>
        <dd>{{ formatDateTime(snapshot.deliveredAt, locale) }}</dd>
      </div>
    </dl>
  </section>
</template>

<style scoped>
.qb-map-card {
  display: grid;
  gap: 1rem;
}

.qb-map-card__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
}

.qb-map-card__header h2 {
  margin: 0.2rem 0 0;
  font-size: 1.05rem;
}

.qb-map {
  position: relative;
  width: 100%;
  aspect-ratio: 16 / 9;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: #edf3ee;
  isolation: isolate;
}

.qb-map__canvas {
  display: block;
  width: 100%;
  height: 100%;
}

.qb-map__blocks {
  fill: #dfe8e1;
}

.qb-map__park {
  fill: #d3e6d8;
}

.qb-map__roads {
  fill: none;
  stroke: #ffffff;
  stroke-width: 26;
  stroke-linecap: round;
}

.qb-map__road-centers {
  fill: none;
  stroke: #d6e0d9;
  stroke-width: 2;
  stroke-dasharray: 12 12;
}

.qb-map__route-shadow {
  fill: none;
  stroke: #ffffff;
  stroke-width: 11;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.qb-map__route {
  fill: none;
  stroke: #1f7a5c;
  stroke-width: 4;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-dasharray: 10 8;
}

.qb-map-marker {
  position: absolute;
  z-index: 2;
  display: grid;
  place-items: center;
  width: 2.15rem;
  height: 2.15rem;
  border: 2px solid #ffffff;
  border-radius: 50%;
  color: #ffffff;
  transform: translate(-50%, -50%);
  box-shadow: 0 3px 12px rgb(20 33 28 / 26%);
  transition:
    left 600ms ease,
    top 600ms ease;
}

.qb-map-marker--store {
  background: #1f7a5c;
}

.qb-map-marker--destination {
  background: #b94b3c;
}

.qb-map-marker--courier {
  z-index: 3;
  background: #245a7a;
  animation: qb-courier-pulse 1.8s ease-in-out infinite;
}

.qb-map__legend {
  position: absolute;
  left: 0.7rem;
  bottom: 0.7rem;
  z-index: 4;
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem 0.7rem;
  max-width: calc(100% - 1.4rem);
  padding: 0.35rem 0.55rem;
  border: 1px solid rgb(200 213 204 / 82%);
  border-radius: calc(var(--ui-radius) - 0.1rem);
  background: rgb(255 255 255 / 88%);
  color: #52675c;
  font-size: 0.68rem;
  font-weight: 600;
  line-height: 1.2;
}

.qb-map__legend span {
  display: inline-flex;
  align-items: center;
  gap: 0.28rem;
}

.qb-map__legend-dot {
  display: inline-block;
  width: 0.55rem;
  height: 0.55rem;
  border-radius: 50%;
}

.qb-map__legend-dot--store {
  background: #1f7a5c;
}

.qb-map__legend-dot--delivery {
  background: #b94b3c;
}

.qb-map-route,
.qb-map-timestamps {
  display: grid;
  gap: 0.75rem;
  margin: 0;
}

.qb-map-route {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.qb-map-timestamps {
  grid-template-columns: repeat(3, minmax(0, 1fr));
  padding-top: 0.85rem;
  border-top: 1px solid var(--ui-border);
}

.qb-map-route dt,
.qb-map-timestamps dt {
  color: #65786e;
  font-size: 0.7rem;
  font-weight: 700;
  text-transform: uppercase;
}

.qb-map-route dd,
.qb-map-timestamps dd {
  display: grid;
  gap: 0.18rem;
  margin: 0.25rem 0 0;
  font-size: 0.82rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.qb-map-route dd span {
  color: #52675c;
}

@keyframes qb-courier-pulse {
  50% {
    box-shadow: 0 0 0 0.45rem rgb(36 90 122 / 18%);
  }
}

@media (prefers-reduced-motion: reduce) {
  .qb-map-marker,
  .qb-map-marker--courier {
    transition: none;
    animation: none;
  }
}

@media (max-width: 639px) {
  .qb-map-card__header {
    flex-direction: column;
  }

  .qb-map-route,
  .qb-map-timestamps {
    grid-template-columns: minmax(0, 1fr);
  }

  .qb-map-marker {
    width: 1.9rem;
    height: 1.9rem;
  }

  .qb-map__legend {
    left: 0.45rem;
    bottom: 0.45rem;
    padding: 0.28rem 0.4rem;
    font-size: 0.6rem;
  }
}
</style>
