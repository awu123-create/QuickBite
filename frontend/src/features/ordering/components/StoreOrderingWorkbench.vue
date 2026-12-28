<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import type { StoreMenuItem } from '@/shared/api/generated/models'
import { formatMoney, mediaUrl } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { QbBadge, QbLoadingPanel, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { useQueryClient } from '@tanstack/vue-query'
import {
  ArrowLeft,
  ArrowRight,
  Clock,
  LoaderCircle,
  MapPin,
  Minus,
  Plus,
  ReceiptText,
  ShoppingBag,
  Store,
  Trash2,
  UtensilsCrossed,
} from '@lucide/vue'
import { computed, ref } from 'vue'
import { clearCartCommand, removeCartItemCommand, saveCartItemCommand } from '../commands'
import { orderingLabels } from '../labels'
import { useCartQuery, useStoreMenuQuery } from '../queries'

const props = defineProps<{ storeId: number | null }>()
const emit = defineEmits<{
  back: []
  'sign-in': []
  checkout: [storeId: number]
  'open-orders': []
}>()

const labels = computed(() => orderingLabels[locale.value])
const queryClient = useQueryClient()
const menuPanelElement = ref<HTMLElement | null>(null)
const storeIdRef = computed(() => props.storeId)
const menuQuery = useStoreMenuQuery(storeIdRef)
const cartQuery = useCartQuery(storeIdRef)
const busyItemId = ref<number | null>(null)
const clearingCart = ref(false)
const actionError = ref('')
const activeCategoryId = ref<number | null>(null)
const failedImagePaths = ref(new Set<string>())

const menu = computed(() => menuQuery.data.value ?? null)
const cart = computed(() => cartQuery.data.value ?? null)
const storeOpen = computed(() => menu.value?.isOpen ?? false)
const cartErrorStatus = computed(() => {
  const error = cartQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})
const menuErrorStatus = computed(() => {
  const error = menuQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})
const categoryGroups = computed(() => {
  if (!menu.value) return []
  return menu.value.categories
    .map((category) => ({
      ...category,
      items: menu.value?.items.filter((item) => item.categoryId === category.categoryId) ?? [],
    }))
    .filter((group) => group.items.length > 0)
})
const cartQuantities = computed(
  () => new Map((cart.value?.items ?? []).map((item) => [item.itemId, item.quantity])),
)
const cartHasUnavailable = computed(
  () => cart.value?.items.some((item) => !item.isAvailable) ?? false,
)
const canCheckout = computed(
  () =>
    props.storeId !== null &&
    cart.value !== null &&
    cart.value.items.length > 0 &&
    cart.value.storeOpen &&
    !cartHasUnavailable.value &&
    busyItemId.value === null &&
    !clearingCart.value,
)

async function changeQuantity(itemId: number, nextQuantity: number): Promise<void> {
  if (busyItemId.value !== null) return
  busyItemId.value = itemId
  actionError.value = ''
  try {
    if (nextQuantity <= 0) {
      await removeCartItemCommand(queryClient, itemId)
    } else {
      await saveCartItemCommand(queryClient, itemId, nextQuantity)
    }
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      emit('sign-in')
    } else if (error instanceof ApiRequestError && error.status === 409) {
      actionError.value = labels.value.common.cartChanged
      await cartQuery.refetch()
    } else if (error instanceof ApiRequestError && error.status === 403) {
      emit('sign-in')
    } else {
      actionError.value = labels.value.common.loadFailedDescription
    }
  } finally {
    busyItemId.value = null
  }
}

async function clearCart(): Promise<void> {
  if (props.storeId === null || clearingCart.value || busyItemId.value !== null) return
  clearingCart.value = true
  actionError.value = ''
  try {
    await clearCartCommand(queryClient, props.storeId)
  } catch (error) {
    if (error instanceof ApiRequestError && (error.status === 401 || error.status === 403)) {
      emit('sign-in')
    } else {
      actionError.value = labels.value.common.loadFailedDescription
    }
  } finally {
    clearingCart.value = false
  }
}

function addItem(item: StoreMenuItem): void {
  if (!item.isAvailable) return
  void changeQuantity(item.itemId, (cartQuantities.value.get(item.itemId) ?? 0) + 1)
}

function stepFromCart(itemId: number, currentQuantity: number, delta: number): void {
  void changeQuantity(itemId, currentQuantity + delta)
}

function goCheckout(): void {
  if (props.storeId !== null && canCheckout.value) emit('checkout', props.storeId)
}

function itemImageUrl(item: StoreMenuItem): string | null {
  if (!item.imageUrl || failedImagePaths.value.has(item.imageUrl)) return null
  return mediaUrl(item.imageUrl)
}

function markImageFailed(path: string | null | undefined): void {
  if (path) failedImagePaths.value.add(path)
}

function scrollToCategory(categoryId: number): void {
  activeCategoryId.value = categoryId
  const target = menuPanelElement.value?.querySelector(`[data-category-id="${categoryId}"]`)
  if (!(target instanceof HTMLElement)) return
  target.scrollIntoView({
    behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth',
    block: 'start',
  })
}
</script>

<template>
  <section class="qb-store-ordering">
    <header class="qb-page-heading qb-store-ordering__heading">
      <div>
        <Button type="button" class="qb-button qb-store-ordering__back" @click="emit('back')">
          <ArrowLeft :size="15" aria-hidden="true" />
          <span>{{ labels.store.backToStores }}</span>
        </Button>
        <p class="qb-eyebrow">{{ labels.store.eyebrow }}</p>
        <h1 class="qb-page-heading__title">{{ menu?.name ?? labels.store.menuTitle }}</h1>
        <p v-if="menu?.description" class="qb-page-heading__description">
          {{ menu.description }}
        </p>
      </div>
      <div v-if="menu" class="qb-store-ordering__meta">
        <QbBadge :tone="menu.isOpen ? 'success' : 'danger'">
          {{ menu.isOpen ? labels.search.open : labels.search.closed }}
        </QbBadge>
        <span><MapPin :size="14" aria-hidden="true" /> {{ menu.address }}, {{ menu.city }}</span>
        <span><Clock :size="14" aria-hidden="true" /> {{ menu.openingHours }}</span>
      </div>
    </header>

    <div v-if="storeId === null" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.common.loadFailedTitle"
        :description="labels.common.loadFailedDescription"
      />
    </div>

    <QbLoadingPanel v-else-if="menuQuery.isPending.value" :message="labels.common.loading" />

    <div v-else-if="menuQuery.isError.value" class="qb-inline-state">
      <QbState
        kind="error"
        :title="
          menuErrorStatus === 404 ? labels.store.categoriesEmpty : labels.common.loadFailedTitle
        "
        :description="labels.common.loadFailedDescription"
        :action-label="labels.common.retry"
        @action="menuQuery.refetch()"
      />
    </div>

    <div v-else class="qb-store-ordering__layout">
      <section ref="menuPanelElement" class="qb-menu-panel" :aria-label="labels.store.menuTitle">
        <header class="qb-menu-panel__header">
          <div>
            <h2>{{ labels.store.menuTitle }}</h2>
            <p>{{ labels.store.menuDescription }}</p>
          </div>
          <Store :size="20" aria-hidden="true" />
        </header>

        <nav
          v-if="categoryGroups.length > 1"
          class="qb-menu-category-nav"
          :aria-label="labels.store.menuTitle"
        >
          <Button
            v-for="category in categoryGroups"
            :key="category.categoryId"
            type="button"
            class="qb-menu-category-chip"
            :data-active="
              (activeCategoryId ?? categoryGroups[0]?.categoryId) === category.categoryId
                ? 'true'
                : undefined
            "
            :aria-pressed="
              (activeCategoryId ?? categoryGroups[0]?.categoryId) === category.categoryId
            "
            @click="scrollToCategory(category.categoryId)"
          >
            {{ category.name }}
          </Button>
        </nav>

        <div v-if="categoryGroups.length === 0" class="qb-inline-state">
          <QbState
            kind="empty"
            :title="labels.store.categoriesEmpty"
            :description="labels.store.cartEmptyDescription"
          />
        </div>

        <section
          v-for="category in categoryGroups"
          :key="category.categoryId"
          class="qb-menu-category"
          :data-category-id="category.categoryId"
        >
          <h3>{{ category.name }}</h3>
          <div class="qb-menu-list">
            <article
              v-for="item in category.items"
              :key="item.itemId"
              class="qb-menu-item"
              :data-item-id="item.itemId"
            >
              <div class="qb-menu-item__media">
                <img
                  v-if="itemImageUrl(item)"
                  :src="itemImageUrl(item) ?? undefined"
                  :alt="item.name"
                  loading="lazy"
                  @error="markImageFailed(item.imageUrl)"
                />
                <UtensilsCrossed v-else :size="21" aria-hidden="true" />
              </div>
              <div class="qb-menu-item__copy">
                <div class="qb-menu-item__title">
                  <h4>{{ item.name }}</h4>
                  <QbBadge v-if="!item.isAvailable" tone="neutral">
                    {{ labels.store.soldOut }}
                  </QbBadge>
                </div>
                <p v-if="item.description">{{ item.description }}</p>
                <strong>{{ formatMoney(item.price, locale) }}</strong>
              </div>

              <div v-if="(cartQuantities.get(item.itemId) ?? 0) > 0" class="qb-quantity">
                <Button
                  type="button"
                  class="qb-quantity__button"
                  :aria-label="labels.store.decrease"
                  :disabled="busyItemId !== null"
                  @click="stepFromCart(item.itemId, cartQuantities.get(item.itemId) ?? 1, -1)"
                >
                  <Minus :size="14" aria-hidden="true" />
                </Button>
                <span>{{ cartQuantities.get(item.itemId) }}</span>
                <Button
                  type="button"
                  class="qb-quantity__button"
                  :aria-label="labels.store.increase"
                  :disabled="busyItemId !== null || !item.isAvailable"
                  @click="stepFromCart(item.itemId, cartQuantities.get(item.itemId) ?? 0, 1)"
                >
                  <Plus :size="14" aria-hidden="true" />
                </Button>
              </div>

              <Button
                v-else
                type="button"
                class="qb-button qb-button--primary"
                data-variant="solid"
                :disabled="!item.isAvailable || busyItemId !== null || !storeOpen"
                @click="addItem(item)"
              >
                <LoaderCircle
                  v-if="busyItemId === item.itemId"
                  :size="15"
                  class="animate-spin motion-reduce:animate-none"
                  aria-hidden="true"
                />
                <Plus v-else :size="15" aria-hidden="true" />
                <span>{{
                  busyItemId === item.itemId ? labels.store.adding : labels.store.add
                }}</span>
              </Button>
            </article>
          </div>
        </section>
      </section>

      <aside class="qb-card qb-cart-panel" :aria-label="labels.store.cartTitle">
        <header class="qb-cart-panel__header">
          <div>
            <p class="qb-eyebrow">{{ labels.store.cartTitle }}</p>
            <h2>{{ labels.store.cartTitle }}</h2>
            <p>{{ labels.store.cartDescription }}</p>
          </div>
          <ShoppingBag :size="20" aria-hidden="true" />
        </header>

        <p v-if="actionError" class="qb-alert qb-alert--danger" role="alert">{{ actionError }}</p>

        <div v-if="cartErrorStatus === 401" class="qb-cart-panel__state">
          <QbState
            kind="forbidden"
            :title="labels.common.signInTitle"
            :description="labels.store.signInCart"
            :action-label="labels.common.signIn"
            @action="emit('sign-in')"
          />
        </div>

        <div v-else-if="cartErrorStatus === 403" class="qb-cart-panel__state">
          <QbState
            kind="forbidden"
            :title="labels.common.forbiddenTitle"
            :description="labels.common.forbiddenDescription"
          />
        </div>

        <QbLoadingPanel
          v-else-if="cartQuery.isPending.value"
          :message="labels.common.loading"
          :card="false"
        />

        <div v-else-if="cartQuery.isError.value" class="qb-cart-panel__state">
          <QbState
            kind="error"
            :title="labels.common.loadFailedTitle"
            :description="labels.common.loadFailedDescription"
            :action-label="labels.common.retry"
            @action="cartQuery.refetch()"
          />
        </div>

        <div v-else-if="!cart || cart.items.length === 0" class="qb-cart-panel__state">
          <QbState
            kind="empty"
            :title="labels.store.cartEmptyTitle"
            :description="labels.store.cartEmptyDescription"
          />
        </div>

        <template v-else>
          <ul class="qb-cart-items">
            <li v-for="item in cart.items" :key="item.itemId">
              <div>
                <strong>{{ item.name }}</strong>
                <span v-if="!item.isAvailable">{{ labels.store.soldOut }}</span>
              </div>
              <div class="qb-cart-item__controls">
                <div class="qb-quantity">
                  <Button
                    type="button"
                    class="qb-quantity__button"
                    :aria-label="labels.store.decrease"
                    :disabled="busyItemId !== null"
                    @click="stepFromCart(item.itemId, item.quantity, -1)"
                  >
                    <Minus :size="14" aria-hidden="true" />
                  </Button>
                  <span>{{ item.quantity }}</span>
                  <Button
                    type="button"
                    class="qb-quantity__button"
                    :aria-label="labels.store.increase"
                    :disabled="busyItemId !== null || !item.isAvailable"
                    @click="stepFromCart(item.itemId, item.quantity, 1)"
                  >
                    <Plus :size="14" aria-hidden="true" />
                  </Button>
                </div>
                <strong>{{ formatMoney(item.lineTotal, locale) }}</strong>
              </div>
            </li>
          </ul>

          <div v-if="!cart.storeOpen" class="qb-alert qb-alert--danger" role="alert">
            {{ labels.store.closedNotice }}
          </div>
          <div v-else-if="cartHasUnavailable" class="qb-alert qb-alert--danger" role="alert">
            {{ labels.store.unavailableNotice }}
          </div>

          <dl class="qb-cart-total">
            <div>
              <dt>{{ labels.store.totalItems }}</dt>
              <dd>{{ cart.totalQuantity }}</dd>
            </div>
            <div>
              <dt>{{ labels.store.subtotal }}</dt>
              <dd>{{ formatMoney(cart.subtotal, locale) }}</dd>
            </div>
          </dl>

          <Button
            type="button"
            class="qb-button qb-cart-panel__clear"
            :disabled="clearingCart || busyItemId !== null"
            @click="clearCart"
          >
            <LoaderCircle
              v-if="clearingCart"
              :size="15"
              class="animate-spin motion-reduce:animate-none"
              aria-hidden="true"
            />
            <Trash2 v-else :size="15" aria-hidden="true" />
            <span>{{ clearingCart ? labels.store.clearingCart : labels.store.clearCart }}</span>
          </Button>

          <Button
            type="button"
            class="qb-button qb-button--primary qb-cart-panel__checkout"
            data-variant="solid"
            :disabled="!canCheckout"
            @click="goCheckout"
          >
            <ReceiptText :size="16" aria-hidden="true" />
            <span>{{ labels.store.checkout }}</span>
            <ArrowRight :size="16" aria-hidden="true" />
          </Button>
        </template>

        <Button type="button" class="qb-button qb-cart-panel__orders" @click="emit('open-orders')">
          {{ labels.store.viewOrders }}
        </Button>
      </aside>
    </div>

    <div v-if="cart && cart.items.length > 0" class="qb-mobile-cart-bar">
      <span class="qb-mobile-cart-bar__icon" aria-hidden="true">
        <ShoppingBag :size="20" />
        <strong>{{ cart.totalQuantity }}</strong>
      </span>
      <span class="qb-mobile-cart-bar__total">
        <small>{{ labels.store.subtotal }}</small>
        <strong>{{ formatMoney(cart.subtotal, locale) }}</strong>
      </span>
      <Button
        type="button"
        class="qb-mobile-cart-bar__action"
        :disabled="!canCheckout"
        @click="goCheckout"
      >
        <span>{{ labels.store.checkout }}</span>
        <ArrowRight :size="16" aria-hidden="true" />
      </Button>
    </div>
  </section>
</template>

<style scoped>
.qb-store-ordering {
  display: grid;
  gap: 1rem;
}

.qb-store-ordering__heading {
  align-items: flex-start;
  margin: 0;
}

.qb-store-ordering__back {
  min-height: 2rem;
  padding: 0.3rem 0.55rem;
  margin-bottom: 0.65rem;
  font-size: 0.75rem;
}

.qb-store-ordering__meta {
  display: grid;
  justify-items: end;
  gap: 0.4rem;
  color: #52675c;
  font-size: 0.78rem;
  text-align: right;
}

.qb-store-ordering__meta span {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
}

.qb-store-ordering__layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(18rem, 22rem);
  align-items: start;
  gap: 1rem;
}

.qb-menu-panel {
  min-width: 0;
  padding: 1.1rem 1.25rem;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: var(--ui-background);
}

.qb-menu-panel__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
  padding-bottom: 0.9rem;
  border-bottom: 1px solid var(--ui-border);
}

.qb-menu-panel__header h2 {
  margin: 0;
  font-size: 1rem;
}

.qb-menu-panel__header p {
  margin: 0.25rem 0 0;
  color: #65786e;
  font-size: 0.8rem;
  line-height: 1.55;
}

.qb-menu-category-nav {
  display: flex;
  gap: 0.45rem;
  padding: 0.75rem 0 0.25rem;
  overflow-x: auto;
  scrollbar-width: none;
}

.qb-menu-category-nav::-webkit-scrollbar {
  display: none;
}

.qb-menu-category-chip {
  flex: 0 0 auto;
  min-height: 2rem;
  padding: 0.3rem 0.65rem;
  border-color: #dce4de;
  border-radius: 999px;
  background: #f5f7f5;
  color: #52675c;
  font-size: 0.75rem;
}

.qb-menu-category-chip[data-active='true'] {
  border-color: #f0c400;
  background: #ffe16b;
  color: #20251f;
}

.qb-menu-category {
  padding-top: 1rem;
  scroll-margin-top: 5.5rem;
}

.qb-menu-category + .qb-menu-category {
  margin-top: 0.35rem;
  border-top: 1px solid #e2eae4;
}

.qb-menu-category > h3 {
  margin: 0 0 0.5rem;
  color: #52675c;
  font-size: 0.78rem;
  font-weight: 750;
  letter-spacing: 0;
}

.qb-menu-list {
  display: grid;
}

.qb-menu-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  padding: 0.8rem 0;
}

.qb-menu-item + .qb-menu-item {
  border-top: 1px solid #edf1ee;
}

.qb-menu-item__media {
  display: grid;
  flex: 0 0 5rem;
  place-items: center;
  align-self: flex-start;
  width: 5rem;
  aspect-ratio: 4 / 3;
  overflow: hidden;
  border-radius: calc(var(--ui-radius) - 0.1rem);
  background: #e8f0ea;
  color: #7b8f83;
}

.qb-menu-item__media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.qb-menu-item__copy {
  flex: 1 1 auto;
  min-width: 0;
}

.qb-menu-item__title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.45rem;
}

.qb-menu-item h4 {
  margin: 0;
  font-size: 0.9rem;
  line-height: 1.4;
}

.qb-menu-item p {
  margin: 0.25rem 0 0.35rem;
  color: #65786e;
  font-size: 0.78rem;
  line-height: 1.55;
}

.qb-menu-item__copy > strong {
  color: #35483f;
  font-size: 0.82rem;
  font-variant-numeric: tabular-nums;
}

.qb-quantity {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 0.2rem;
  padding: 0.18rem;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: #ffffff;
}

.qb-quantity__button {
  display: grid;
  place-items: center;
  width: 1.95rem;
  height: 1.95rem;
  padding: 0;
  border: 0;
  border-radius: calc(var(--ui-radius) - 0.15rem);
  background: transparent;
  color: #17563f;
}

.qb-quantity__button:hover:not(:disabled) {
  background: #e4efe8;
}

.qb-quantity__button:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

.qb-quantity > span {
  min-width: 1.5rem;
  color: var(--ui-foreground);
  font-size: 0.8rem;
  font-weight: 700;
  text-align: center;
  font-variant-numeric: tabular-nums;
}

.qb-cart-panel {
  position: sticky;
  top: 1rem;
  display: grid;
  gap: 0.9rem;
  min-width: 0;
}

.qb-cart-panel__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
}

.qb-cart-panel__header h2 {
  margin: 0.15rem 0 0;
  font-size: 1.05rem;
}

.qb-cart-panel__header p:last-child {
  margin: 0.25rem 0 0;
  color: #65786e;
  font-size: 0.76rem;
  line-height: 1.5;
}

.qb-cart-panel__state {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
}

.qb-cart-items {
  display: grid;
  gap: 0.7rem;
  padding: 0;
  margin: 0;
  list-style: none;
}

.qb-cart-items > li {
  display: grid;
  gap: 0.45rem;
  padding-bottom: 0.7rem;
  border-bottom: 1px solid var(--ui-border);
}

.qb-cart-items > li > div:first-child {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.5rem;
}

.qb-cart-items strong {
  font-size: 0.82rem;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.qb-cart-items > li > div:first-child span {
  color: #9b3c2d;
  font-size: 0.7rem;
  font-weight: 650;
}

.qb-cart-item__controls {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
}

.qb-cart-item__controls > strong {
  font-variant-numeric: tabular-nums;
}

.qb-cart-total {
  display: grid;
  gap: 0.35rem;
  padding-top: 0.75rem;
  margin: 0;
  border-top: 1px solid var(--ui-border);
}

.qb-cart-total div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
}

.qb-cart-total dt {
  color: #65786e;
  font-size: 0.76rem;
}

.qb-cart-total dd {
  margin: 0;
  font-size: 0.86rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.qb-cart-panel__checkout,
.qb-cart-panel__orders,
.qb-cart-panel__clear {
  width: 100%;
}

.qb-cart-panel__clear {
  border-color: #e7c4c4;
  color: #b42318;
}

.qb-mobile-cart-bar {
  display: none;
}

@media (max-width: 899px) {
  .qb-store-ordering__layout {
    grid-template-columns: 1fr;
  }

  .qb-cart-panel {
    position: static;
  }

  .qb-store-ordering {
    padding-bottom: 4.75rem;
  }

  .qb-mobile-cart-bar {
    position: sticky;
    bottom: 0.65rem;
    z-index: 50;
    display: flex;
    align-items: center;
    gap: 0.7rem;
    padding: 0.55rem 0.6rem;
    border: 1px solid #303632;
    border-radius: var(--ui-radius);
    background: #202522;
    color: #ffffff;
    box-shadow: 0 8px 24px rgb(20 33 28 / 22%);
  }

  .qb-mobile-cart-bar__icon {
    position: relative;
    display: grid;
    flex: 0 0 auto;
    place-items: center;
    width: 2.45rem;
    height: 2.45rem;
    border-radius: var(--ui-radius);
    background: #303632;
    color: #ffe16b;
  }

  .qb-mobile-cart-bar__icon strong {
    position: absolute;
    top: -0.35rem;
    right: -0.35rem;
    display: grid;
    place-items: center;
    min-width: 1.15rem;
    height: 1.15rem;
    padding-inline: 0.2rem;
    border: 2px solid #202522;
    border-radius: 999px;
    background: #ff5a36;
    color: #ffffff;
    font-size: 0.62rem;
    line-height: 1;
  }

  .qb-mobile-cart-bar__total {
    display: grid;
    flex: 1 1 auto;
    gap: 0.08rem;
    min-width: 0;
  }

  .qb-mobile-cart-bar__total small {
    color: #b9c3bc;
    font-size: 0.66rem;
  }

  .qb-mobile-cart-bar__total strong {
    overflow: hidden;
    color: #ffe16b;
    font-size: 0.92rem;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .qb-mobile-cart-bar__action {
    flex: 0 0 auto;
    min-height: 2.55rem;
    padding: 0.45rem 0.7rem;
    border-color: #ffd100;
    background: #ffd100;
    color: #20251f;
    font-size: 0.78rem;
    font-weight: 750;
  }

  .qb-mobile-cart-bar__action:disabled {
    opacity: 0.48;
  }
}

@media (max-width: 639px) {
  .qb-store-ordering__meta {
    justify-items: start;
    text-align: left;
  }

  .qb-menu-item {
    align-items: stretch;
    flex-direction: column;
  }

  .qb-menu-item > .qb-button,
  .qb-menu-item > .qb-quantity {
    align-self: flex-start;
  }
}
</style>
