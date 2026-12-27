<script setup lang="ts">
import type { TrackingSnapshot } from '@/shared/api/generated/models'
import { orderStatusLabel } from '@/shared/domain/orderStatus'
import { formatDateTime } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge } from '@/shared/ui'
import { MapPin, Navigation } from '@lucide/vue'
import L, { type LayerGroup, type Map as LeafletMap } from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { createBoundingBox, geocodeAddress, interpolatePoint, type GeoPoint } from '../geocoding'
import { trackingLabels } from '../labels'

const props = defineProps<{ snapshot: TrackingSnapshot }>()

const labels = computed(() => trackingLabels[locale.value])
const mapElement = ref<HTMLDivElement | null>(null)
const storePoint = ref<GeoPoint | null>(null)
const deliveryPoint = ref<GeoPoint | null>(null)
const locating = ref(false)
const geocodingFailed = ref(false)
const now = ref(Date.now())

let geocodeController: AbortController | null = null
let clock: ReturnType<typeof setInterval> | null = null
let map: LeafletMap | null = null
let routeLayers: LayerGroup | null = null

const box = computed(() => {
  const points = [storePoint.value, deliveryPoint.value].filter(
    (point): point is GeoPoint => point !== null,
  )
  return createBoundingBox(points)
})

const courierPoint = computed<GeoPoint | null>(() => {
  const store = storePoint.value
  const delivery = deliveryPoint.value
  if (!store || !delivery) return null

  if (props.snapshot.status === 'DELIVERED') return delivery
  if (props.snapshot.status !== 'DELIVERING') return store

  const pickedUpAt = props.snapshot.pickedUpAt
    ? new Date(props.snapshot.pickedUpAt).getTime()
    : Number.NaN
  if (Number.isNaN(pickedUpAt)) return store

  const elapsedMinutes = Math.max(0, (now.value - pickedUpAt) / 60_000)
  const progress = Math.min(0.94, elapsedMinutes / 30)
  return interpolatePoint(store, delivery, progress)
})

function addPoint(point: GeoPoint, color: string, label: string, radius: number): void {
  if (!routeLayers) return
  const marker = L.circleMarker([point.latitude, point.longitude], {
    radius,
    color: '#ffffff',
    weight: 2,
    fillColor: color,
    fillOpacity: 1,
  })
    .addTo(routeLayers)
    .bindTooltip(label, {
      direction: 'top',
      offset: [0, -8],
      opacity: 0.95,
    })
  const element = marker.getElement()
  element?.setAttribute('role', 'img')
  element?.setAttribute('aria-label', label)
}

function syncMapLayers(): void {
  if (!routeLayers) return
  routeLayers.clearLayers()

  const store = storePoint.value
  const delivery = deliveryPoint.value
  if (store && delivery) {
    L.polyline(
      [
        [store.latitude, store.longitude],
        [delivery.latitude, delivery.longitude],
      ],
      {
        color: '#1f7a5c',
        weight: 4,
        opacity: 0.82,
        dashArray: '8 8',
        interactive: false,
      },
    ).addTo(routeLayers)
  }

  if (store) {
    addPoint(store, '#1f7a5c', labels.value.storeLocation, 8)
  }
  if (delivery) {
    addPoint(delivery, '#b94b3c', labels.value.deliveryLocation, 8)
  }
  if (courierPoint.value && props.snapshot.assignedAt) {
    addPoint(courierPoint.value, '#245a7a', labels.value.courierRoutePosition, 7)
  }
}

function fitMapToRoute(): void {
  const bounds = box.value
  if (!map || !bounds) return
  map.fitBounds(
    [
      [bounds.south, bounds.west],
      [bounds.north, bounds.east],
    ],
    {
      padding: [36, 36],
      maxZoom: 15,
      animate: false,
    },
  )
}

function initializeMap(): void {
  if (!mapElement.value || map) return
  map = L.map(mapElement.value, {
    center: [31.2304, 121.4737],
    zoom: 11,
    minZoom: 3,
    maxZoom: 19,
    scrollWheelZoom: false,
    zoomControl: true,
    attributionControl: true,
  })
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    subdomains: 'abc',
    maxZoom: 19,
    attribution:
      '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
  }).addTo(map)
  routeLayers = L.layerGroup().addTo(map)
  syncMapLayers()
  fitMapToRoute()
}

async function locateAddresses(): Promise<void> {
  geocodeController?.abort()
  geocodeController = new AbortController()
  const signal = geocodeController.signal

  storePoint.value = null
  deliveryPoint.value = null
  geocodingFailed.value = false
  locating.value = true

  const storeQuery = [
    props.snapshot.storeName,
    props.snapshot.storeAddress,
    props.snapshot.storeCity,
  ]
    .filter(Boolean)
    .join(', ')
  const deliveryQuery = [props.snapshot.deliveryAddress, props.snapshot.storeCity]
    .filter(Boolean)
    .join(', ')

  const store = await geocodeAddress(storeQuery, signal)
  if (signal.aborted) return
  const delivery = await geocodeAddress(deliveryQuery, signal)
  if (signal.aborted) return

  storePoint.value = store
  deliveryPoint.value = delivery
  locating.value = false
  geocodingFailed.value = !store || !delivery
}

watch(
  () => [
    props.snapshot.storeName,
    props.snapshot.storeAddress,
    props.snapshot.storeCity,
    props.snapshot.deliveryAddress,
  ],
  () => {
    void locateAddresses()
  },
  { immediate: true },
)

watch([storePoint, deliveryPoint, courierPoint, locale], syncMapLayers)
watch(box, fitMapToRoute, { flush: 'post' })

clock = setInterval(() => {
  now.value = Date.now()
}, 30_000)

onMounted(initializeMap)

onBeforeUnmount(() => {
  geocodeController?.abort()
  if (clock) clearInterval(clock)
  routeLayers = null
  map?.remove()
  map = null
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
      <div ref="mapElement" class="qb-map__canvas" role="region" :aria-label="labels.mapTitle" />

      <div v-if="locating" class="qb-map__fallback" role="status" aria-live="polite">
        <MapPin :size="22" aria-hidden="true" />
        <span>{{ labels.mapLoading }}</span>
      </div>

      <div
        v-else-if="!storePoint || !deliveryPoint"
        class="qb-map__fallback qb-map__fallback--notice"
      >
        <MapPin :size="22" aria-hidden="true" />
        <span>{{ labels.mapFallback }}</span>
      </div>
    </div>

    <p v-if="geocodingFailed" class="qb-note">{{ labels.mapFallback }}</p>
    <p v-if="snapshot.status === 'DELIVERING' && courierPoint" class="qb-note">
      {{ labels.mapApproximate }}
    </p>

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
  min-height: 18rem;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: #e8eee9;
  isolation: isolate;
}

.qb-map__canvas {
  width: 100%;
  height: 22rem;
  min-height: 18rem;
  background: #e8eee9;
  font-family: inherit;
}

.qb-map :deep(.leaflet-tile-pane) {
  filter: saturate(0.82) contrast(0.96);
}

.qb-map :deep(.leaflet-control-attribution) {
  font-size: 0.62rem;
}

.qb-map__fallback {
  position: absolute;
  inset: 0;
  z-index: 1000;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.65rem;
  padding: 1.5rem;
  background: rgb(232 238 233 / 92%);
  color: #52675c;
  font-size: 0.85rem;
  line-height: 1.6;
  text-align: center;
}

.qb-map__fallback--notice {
  inset: auto 0.55rem 1.9rem;
  z-index: 800;
  justify-content: flex-start;
  min-height: 0;
  padding: 0.55rem 0.65rem;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: rgb(251 252 250 / 94%);
  font-size: 0.74rem;
  line-height: 1.45;
  text-align: left;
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
  letter-spacing: 0.04em;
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

@media (max-width: 639px) {
  .qb-map-card__header {
    flex-direction: column;
  }

  .qb-map-route,
  .qb-map-timestamps {
    grid-template-columns: 1fr;
  }
}
</style>
