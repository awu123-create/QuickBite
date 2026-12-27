<script setup lang="ts">
import type { MenuCategory, StoreMenu, StoreMenuItem } from '@/shared/api/generated/models'
import { ApiRequestError } from '@/shared/api/request'
import { formatMoney, mediaUrl } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { validateMediaImage } from '@/shared/media'
import { QbBadge, QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldLabel } from '@ui-sdk/vue/field'
import { Input } from '@ui-sdk/vue/input'
import { Switch, SwitchThumb } from '@ui-sdk/vue/switch'
import { Textarea } from '@ui-sdk/vue/textarea'
import { useQueryClient } from '@tanstack/vue-query'
import {
  Check,
  FolderPlus,
  ImageUp,
  LoaderCircle,
  Pencil,
  Plus,
  RefreshCw,
  Store,
  Trash2,
  UtensilsCrossed,
  X,
} from '@lucide/vue'
import { computed, reactive, ref, watch } from 'vue'
import {
  deleteMenuCategoryCommand,
  deleteMenuItemCommand,
  saveMenuCategoryCommand,
  saveMenuItemCommand,
  setMenuItemAvailabilityCommand,
  uploadMenuItemImageCommand,
} from '../commands'
import { merchantMenuLabels } from '../labels'
import { useMerchantMenuQuery } from '../queries'

interface Feedback {
  tone: 'success' | 'danger'
  message: string
}

interface CategoryDraft {
  name: string
  parentId: string
  sortOrder: string
}

interface CategoryEditDraft {
  name: string
  sortOrder: string
}

interface ItemDraft {
  categoryId: string
  name: string
  description: string
  price: string
  isAvailable: boolean
}

const props = defineProps<{ storeId: number | null }>()
const emit = defineEmits<{
  'update:storeId': [storeId: number]
  'sign-in': []
}>()

const labels = computed(() => merchantMenuLabels[locale.value])
const queryClient = useQueryClient()
const storeIdRef = computed(() => props.storeId)
const menuQuery = useMerchantMenuQuery(storeIdRef)
const menu = computed<StoreMenu | null>(() => menuQuery.data.value ?? null)
const failedImagePaths = ref(new Set<string>())

const storeInput = ref(props.storeId?.toString() ?? '')
const storeInputError = ref('')
const busy = ref<string | null>(null)
const feedback = ref<Feedback | null>(null)

const showCategoryForm = ref(false)
const newCategory = reactive<CategoryDraft>({
  name: '',
  parentId: '',
  sortOrder: '0',
})
const editingCategoryId = ref<number | null>(null)
const categoryEdit = reactive<CategoryEditDraft>({ name: '', sortOrder: '0' })
const confirmingCategoryId = ref<number | null>(null)

const showItemForm = ref(false)
const newItem = reactive<ItemDraft>({
  categoryId: '',
  name: '',
  description: '',
  price: '',
  isAvailable: true,
})
const editingItemId = ref<number | null>(null)
const itemEdit = reactive<ItemDraft>({
  categoryId: '',
  name: '',
  description: '',
  price: '',
  isAvailable: true,
})
const confirmingItemId = ref<number | null>(null)

const categories = computed<MenuCategory[]>(() => menu.value?.categories ?? [])
const items = computed<StoreMenuItem[]>(() => menu.value?.items ?? [])
const topLevelCategories = computed(() =>
  categories.value.filter((category) => category.parentId == null),
)
const orderedCategories = computed(() => {
  const ordered: MenuCategory[] = []
  const seen = new Set<number>()
  for (const root of topLevelCategories.value) {
    ordered.push(root)
    seen.add(root.categoryId)
    for (const child of categories.value) {
      if (child.parentId === root.categoryId && !seen.has(child.categoryId)) {
        ordered.push(child)
        seen.add(child.categoryId)
      }
    }
  }
  for (const category of categories.value) {
    if (!seen.has(category.categoryId)) ordered.push(category)
  }
  return ordered
})
const categoryGroups = computed(() =>
  orderedCategories.value.map((category) => ({
    category,
    items: items.value.filter((item) => item.categoryId === category.categoryId),
  })),
)
const categoryNames = computed(
  () => new Map(categories.value.map((category) => [category.categoryId, category.name])),
)
const availableCount = computed(() => items.value.filter((item) => item.isAvailable).length)
const errorStatus = computed(() => {
  const error = menuQuery.error.value
  return error instanceof ApiRequestError ? error.status : null
})

watch(
  () => props.storeId,
  (storeId) => {
    storeInput.value = storeId?.toString() ?? ''
    storeInputError.value = ''
    feedback.value = null
    resetCategoryCreate()
    resetCategoryEdit()
    resetItemCreate()
    resetItemEdit()
    confirmingCategoryId.value = null
    confirmingItemId.value = null
  },
  { immediate: true },
)

function openStore(): void {
  const parsed = Number(storeInput.value)
  if (!Number.isInteger(parsed) || parsed <= 0) {
    storeInputError.value = labels.value.storeInvalid
    return
  }
  storeInputError.value = ''
  emit('update:storeId', parsed)
}

function resetCategoryCreate(): void {
  showCategoryForm.value = false
  newCategory.name = ''
  newCategory.parentId = ''
  newCategory.sortOrder = '0'
}

function resetCategoryEdit(): void {
  editingCategoryId.value = null
  categoryEdit.name = ''
  categoryEdit.sortOrder = '0'
}

function resetItemCreate(): void {
  showItemForm.value = false
  newItem.categoryId = ''
  newItem.name = ''
  newItem.description = ''
  newItem.price = ''
  newItem.isAvailable = true
}

function resetItemEdit(): void {
  editingItemId.value = null
  itemEdit.categoryId = ''
  itemEdit.name = ''
  itemEdit.description = ''
  itemEdit.price = ''
  itemEdit.isAvailable = true
}

function openCategoryCreate(): void {
  if (busy.value !== null) return
  resetCategoryEdit()
  confirmingCategoryId.value = null
  showCategoryForm.value = true
  newCategory.name = ''
  newCategory.parentId = ''
  newCategory.sortOrder = String(categories.value.length)
}

function openCategoryEdit(category: MenuCategory): void {
  if (busy.value !== null) return
  showCategoryForm.value = false
  confirmingCategoryId.value = null
  editingCategoryId.value = category.categoryId
  categoryEdit.name = category.name
  categoryEdit.sortOrder = String(category.sortOrder)
}

function openItemCreate(categoryId?: number): void {
  if (busy.value !== null || categories.value.length === 0) return
  resetItemEdit()
  confirmingItemId.value = null
  showItemForm.value = true
  newItem.categoryId = String(categoryId ?? categories.value[0]?.categoryId ?? '')
  newItem.name = ''
  newItem.description = ''
  newItem.price = ''
  newItem.isAvailable = true
}

function openItemEdit(item: StoreMenuItem): void {
  if (busy.value !== null) return
  showItemForm.value = false
  confirmingItemId.value = null
  editingItemId.value = item.itemId
  itemEdit.categoryId = String(item.categoryId)
  itemEdit.name = item.name
  itemEdit.description = item.description ?? ''
  itemEdit.price = String(item.price)
  itemEdit.isAvailable = item.isAvailable
}

function validInteger(value: string): number | null {
  const parsed = Number(value)
  return Number.isInteger(parsed) && parsed >= 0 ? parsed : null
}

function validPrice(value: string): number | null {
  const parsed = Number(value)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : null
}

function setInvalidInput(): void {
  feedback.value = { tone: 'danger', message: labels.value.invalidInput }
}

function handleMutationError(error: unknown): void {
  if (error instanceof ApiRequestError && error.status === 401) {
    emit('sign-in')
    return
  }
  if (error instanceof ApiRequestError && error.status === 403) {
    feedback.value = { tone: 'danger', message: labels.value.forbiddenDescription }
  } else if (error instanceof ApiRequestError && error.status === 409) {
    feedback.value = { tone: 'danger', message: labels.value.conflict }
  } else if (error instanceof ApiRequestError && error.status === 400) {
    feedback.value = { tone: 'danger', message: labels.value.invalidInput }
  } else {
    feedback.value = { tone: 'danger', message: labels.value.actionFailed }
  }
}

async function runMutation(
  key: string,
  operation: () => Promise<unknown>,
  successMessage: string,
): Promise<boolean> {
  if (busy.value !== null) return false
  busy.value = key
  feedback.value = null
  try {
    await operation()
    feedback.value = { tone: 'success', message: successMessage }
    return true
  } catch (error) {
    handleMutationError(error)
    return false
  } finally {
    busy.value = null
  }
}

async function submitNewCategory(): Promise<void> {
  const storeId = props.storeId
  if (storeId === null) return
  const name = newCategory.name.trim()
  const sortOrder = validInteger(newCategory.sortOrder)
  if (!name || sortOrder === null) {
    setInvalidInput()
    return
  }
  const parentId = newCategory.parentId ? Number(newCategory.parentId) : null
  const saved = await runMutation(
    'category:create',
    () =>
      saveMenuCategoryCommand(queryClient, storeId, null, {
        name,
        parentId,
        sortOrder,
      }),
    labels.value.categoryCreated,
  )
  if (saved) resetCategoryCreate()
}

async function submitCategoryEdit(): Promise<void> {
  const storeId = props.storeId
  if (storeId === null || editingCategoryId.value === null) return
  const name = categoryEdit.name.trim()
  const sortOrder = validInteger(categoryEdit.sortOrder)
  if (!name || sortOrder === null) {
    setInvalidInput()
    return
  }
  const categoryId = editingCategoryId.value
  const saved = await runMutation(
    `category:update:${categoryId}`,
    () =>
      saveMenuCategoryCommand(queryClient, storeId, categoryId, {
        name,
        sortOrder,
      }),
    labels.value.categoryUpdated,
  )
  if (saved) resetCategoryEdit()
}

async function handleDeleteCategory(categoryId: number): Promise<void> {
  const storeId = props.storeId
  if (storeId === null || busy.value !== null) return
  if (confirmingCategoryId.value !== categoryId) {
    confirmingCategoryId.value = categoryId
    confirmingItemId.value = null
    return
  }
  const deleted = await runMutation(
    `category:delete:${categoryId}`,
    () => deleteMenuCategoryCommand(queryClient, storeId, categoryId),
    labels.value.categoryDeleted,
  )
  if (deleted) confirmingCategoryId.value = null
}

async function submitNewItem(): Promise<void> {
  const storeId = props.storeId
  if (storeId === null) return
  const categoryId = Number(newItem.categoryId)
  const name = newItem.name.trim()
  const price = validPrice(newItem.price)
  if (!Number.isInteger(categoryId) || categoryId <= 0 || !name || price === null) {
    setInvalidInput()
    return
  }
  const saved = await runMutation(
    'item:create',
    () =>
      saveMenuItemCommand(queryClient, storeId, null, {
        categoryId,
        name,
        description: newItem.description.trim() || null,
        price,
        isAvailable: newItem.isAvailable,
      }),
    labels.value.dishCreated,
  )
  if (saved) resetItemCreate()
}

async function submitItemEdit(): Promise<void> {
  const storeId = props.storeId
  if (storeId === null || editingItemId.value === null) return
  const categoryId = Number(itemEdit.categoryId)
  const name = itemEdit.name.trim()
  const price = validPrice(itemEdit.price)
  if (!Number.isInteger(categoryId) || categoryId <= 0 || !name || price === null) {
    setInvalidInput()
    return
  }
  const itemId = editingItemId.value
  const saved = await runMutation(
    `item:update:${itemId}`,
    () =>
      saveMenuItemCommand(queryClient, storeId, itemId, {
        categoryId,
        name,
        description: itemEdit.description.trim(),
        price,
        isAvailable: itemEdit.isAvailable,
      }),
    labels.value.dishUpdated,
  )
  if (saved) resetItemEdit()
}

async function handleDeleteItem(itemId: number): Promise<void> {
  const storeId = props.storeId
  if (storeId === null || busy.value !== null) return
  if (confirmingItemId.value !== itemId) {
    confirmingItemId.value = itemId
    confirmingCategoryId.value = null
    return
  }
  const deleted = await runMutation(
    `item:delete:${itemId}`,
    () => deleteMenuItemCommand(queryClient, storeId, itemId),
    labels.value.dishDeleted,
  )
  if (deleted) confirmingItemId.value = null
}

async function changeAvailability(
  item: StoreMenuItem,
  next: boolean,
  details: { cancel: () => void },
): Promise<void> {
  details.cancel()
  const storeId = props.storeId
  if (storeId === null) return
  await runMutation(
    `item:availability:${item.itemId}`,
    () => setMenuItemAvailabilityCommand(queryClient, storeId, item.itemId, next),
    labels.value.availabilityUpdated,
  )
}

function setDraftAvailability(next: boolean, details: { cancel: () => void }): void {
  details.cancel()
  newItem.isAvailable = next
}

function setEditAvailability(next: boolean, details: { cancel: () => void }): void {
  details.cancel()
  itemEdit.isAvailable = next
}

async function uploadImage(item: StoreMenuItem, event: Event): Promise<void> {
  const input = event.target
  if (!(input instanceof HTMLInputElement)) return
  const file = input.files?.[0]
  input.value = ''
  const storeId = props.storeId
  if (!file || storeId === null || busy.value !== null) return

  const invalid = validateMediaImage(file)
  if (invalid === 'type') {
    feedback.value = { tone: 'danger', message: labels.value.imageInvalidType }
    return
  }
  if (invalid === 'size') {
    feedback.value = { tone: 'danger', message: labels.value.imageTooLarge }
    return
  }

  await runMutation(
    `item:upload:${item.itemId}`,
    () => uploadMenuItemImageCommand(queryClient, storeId, item.itemId, file),
    labels.value.imageUploaded,
  )
}

function itemImageUrl(item: StoreMenuItem): string | null {
  if (!item.imageUrl || failedImagePaths.value.has(item.imageUrl)) return null
  return mediaUrl(item.imageUrl)
}

function markImageFailed(path: string | null | undefined): void {
  if (path) failedImagePaths.value.add(path)
}

function categoryName(categoryId: number): string {
  return categoryNames.value.get(categoryId) ?? `#${categoryId}`
}

function isBusy(key: string): boolean {
  return busy.value === key
}
</script>

<template>
  <section class="qb-workbench">
    <header class="qb-page-heading qb-menu-heading">
      <div>
        <p class="qb-eyebrow">{{ labels.title }}</p>
        <h1 class="qb-page-heading__title">{{ labels.title }}</h1>
        <p class="qb-page-heading__description">{{ labels.subtitle }}</p>
      </div>
    </header>

    <section class="qb-toolbar qb-card" :aria-label="labels.storeId">
      <form class="qb-toolbar__form" @submit.prevent="openStore">
        <Field name="merchant-menu-store-id" :invalid="storeInputError ? true : undefined">
          <FieldLabel>{{ labels.storeId }}</FieldLabel>
          <div class="qb-toolbar__control">
            <Input
              v-model:value="storeInput"
              type="number"
              min="1"
              step="1"
              inputmode="numeric"
              :placeholder="labels.storeIdPlaceholder"
            />
            <Button type="submit" class="qb-button qb-button--primary" data-variant="solid">
              <Store :size="16" aria-hidden="true" />
              <span>{{ labels.applyStore }}</span>
            </Button>
          </div>
          <p v-if="storeInputError" class="qb-field-error" role="alert">{{ storeInputError }}</p>
        </Field>
      </form>

      <Button
        type="button"
        class="qb-button qb-toolbar__refresh"
        :disabled="storeId === null || menuQuery.isFetching.value"
        @click="menuQuery.refetch()"
      >
        <RefreshCw
          :size="16"
          :class="menuQuery.isFetching.value ? 'animate-spin motion-reduce:animate-none' : ''"
          aria-hidden="true"
        />
        <span>{{ labels.refresh }}</span>
      </Button>
    </section>

    <div v-if="storeId === null" class="qb-inline-state">
      <QbState
        kind="empty"
        :title="labels.storeRequiredTitle"
        :description="labels.storeRequiredDescription"
      />
    </div>

    <div v-else-if="menuQuery.isPending.value" class="qb-card qb-loading-panel" role="status">
      <LoaderCircle :size="18" class="animate-spin motion-reduce:animate-none" aria-hidden="true" />
      <span>{{ labels.loading }}</span>
    </div>

    <div v-else-if="errorStatus === 401 || errorStatus === 403" class="qb-inline-state">
      <QbState
        kind="forbidden"
        :title="labels.forbiddenTitle"
        :description="labels.forbiddenDescription"
        :action-label="errorStatus === 401 ? labels.signIn : undefined"
        @action="emit('sign-in')"
      />
    </div>

    <div v-else-if="errorStatus === 404" class="qb-inline-state">
      <QbState
        kind="empty"
        :title="labels.notFoundTitle"
        :description="labels.notFoundDescription"
      />
    </div>

    <div v-else-if="menuQuery.isError.value" class="qb-inline-state">
      <QbState
        kind="error"
        :title="labels.loadFailedTitle"
        :description="labels.loadFailedDescription"
        :action-label="labels.retry"
        @action="menuQuery.refetch()"
      />
    </div>

    <template v-else-if="menu">
      <dl class="qb-menu-stats" :aria-label="labels.menuTitle">
        <div>
          <dt>{{ labels.categoryCount }}</dt>
          <dd>{{ categories.length }}</dd>
        </div>
        <div>
          <dt>{{ labels.dishCount }}</dt>
          <dd>{{ items.length }}</dd>
        </div>
        <div>
          <dt>{{ labels.availableCount }}</dt>
          <dd>{{ availableCount }}</dd>
        </div>
      </dl>

      <p
        v-if="feedback"
        class="qb-alert"
        :class="feedback.tone === 'success' ? 'qb-alert--success' : 'qb-alert--danger'"
        :role="feedback.tone === 'success' ? 'status' : 'alert'"
      >
        {{ feedback.message }}
      </p>

      <div class="qb-menu-layout">
        <aside class="qb-category-panel" :aria-label="labels.categoriesTitle">
          <header class="qb-menu-section-header">
            <div>
              <h2>{{ labels.categoriesTitle }}</h2>
              <span>{{ categories.length }}</span>
            </div>
            <Button
              type="button"
              class="qb-button qb-button--primary"
              data-variant="solid"
              :disabled="busy !== null"
              :title="labels.addCategory"
              @click="openCategoryCreate"
            >
              <FolderPlus :size="15" aria-hidden="true" />
              <span>{{ labels.addCategory }}</span>
            </Button>
          </header>

          <form v-if="showCategoryForm" class="qb-menu-form" @submit.prevent="submitNewCategory">
            <Field name="new-category-name">
              <FieldLabel>{{ labels.categoryName }}</FieldLabel>
              <Input
                v-model:value="newCategory.name"
                :maxlength="80"
                :placeholder="labels.categoryNamePlaceholder"
                required
              />
            </Field>
            <div class="qb-menu-form__columns">
              <Field name="new-category-parent">
                <FieldLabel>{{ labels.parentCategory }}</FieldLabel>
                <select v-model="newCategory.parentId" class="qb-native-select">
                  <option value="">{{ labels.topLevelCategory }}</option>
                  <option
                    v-for="category in topLevelCategories"
                    :key="category.categoryId"
                    :value="String(category.categoryId)"
                  >
                    {{ category.name }}
                  </option>
                </select>
              </Field>
              <Field name="new-category-sort">
                <FieldLabel>{{ labels.sortOrder }}</FieldLabel>
                <Input
                  v-model:value="newCategory.sortOrder"
                  type="number"
                  min="0"
                  max="9999"
                  step="1"
                  required
                />
              </Field>
            </div>
            <div class="qb-menu-form__actions">
              <Button
                type="submit"
                class="qb-button qb-button--primary"
                data-variant="solid"
                :disabled="busy !== null"
              >
                <LoaderCircle
                  v-if="isBusy('category:create')"
                  :size="15"
                  class="animate-spin motion-reduce:animate-none"
                  aria-hidden="true"
                />
                <Plus v-else :size="15" aria-hidden="true" />
                <span>{{ labels.save }}</span>
              </Button>
              <Button
                type="button"
                class="qb-button"
                :disabled="busy !== null"
                @click="resetCategoryCreate"
              >
                <X :size="15" aria-hidden="true" />
                <span>{{ labels.cancel }}</span>
              </Button>
            </div>
          </form>

          <div v-if="orderedCategories.length === 0" class="qb-menu-category-empty">
            <QbState
              kind="empty"
              :title="labels.emptyCategoriesTitle"
              :description="labels.emptyCategoriesDescription"
            />
          </div>

          <ul v-else class="qb-category-list">
            <li
              v-for="category in orderedCategories"
              :key="category.categoryId"
              :data-category-id="category.categoryId"
              :data-child="category.parentId != null ? 'true' : undefined"
            >
              <form
                v-if="editingCategoryId === category.categoryId"
                class="qb-category-edit"
                @submit.prevent="submitCategoryEdit"
              >
                <Input v-model:value="categoryEdit.name" :maxlength="80" required />
                <Input
                  v-model:value="categoryEdit.sortOrder"
                  type="number"
                  min="0"
                  max="9999"
                  step="1"
                  required
                />
                <Button
                  type="submit"
                  class="qb-menu-icon-button qb-menu-icon-button--primary"
                  :title="labels.save"
                  :aria-label="labels.save"
                  :disabled="busy !== null"
                >
                  <Check :size="15" aria-hidden="true" />
                </Button>
                <Button
                  type="button"
                  class="qb-menu-icon-button"
                  :title="labels.cancel"
                  :aria-label="labels.cancel"
                  :disabled="busy !== null"
                  @click="resetCategoryEdit"
                >
                  <X :size="15" aria-hidden="true" />
                </Button>
              </form>

              <div v-else class="qb-category-row">
                <div class="qb-category-row__copy">
                  <strong>{{ category.name }}</strong>
                  <span>{{ labels.sortOrder }} {{ category.sortOrder }}</span>
                </div>
                <div class="qb-menu-row-actions">
                  <Button
                    type="button"
                    class="qb-menu-icon-button"
                    :title="labels.edit"
                    :aria-label="`${labels.edit} ${category.name}`"
                    :disabled="busy !== null"
                    @click="openCategoryEdit(category)"
                  >
                    <Pencil :size="15" aria-hidden="true" />
                  </Button>
                  <template v-if="confirmingCategoryId === category.categoryId">
                    <Button
                      type="button"
                      class="qb-menu-icon-button qb-menu-icon-button--danger"
                      :title="labels.confirmDelete"
                      :aria-label="`${labels.confirmDelete} ${category.name}`"
                      :disabled="busy !== null"
                      @click="handleDeleteCategory(category.categoryId)"
                    >
                      <Check :size="15" aria-hidden="true" />
                    </Button>
                    <Button
                      type="button"
                      class="qb-menu-icon-button"
                      :title="labels.cancel"
                      :aria-label="`${labels.cancel} ${category.name}`"
                      :disabled="busy !== null"
                      @click="confirmingCategoryId = null"
                    >
                      <X :size="15" aria-hidden="true" />
                    </Button>
                  </template>
                  <Button
                    v-else
                    type="button"
                    class="qb-menu-icon-button"
                    :title="labels.delete"
                    :aria-label="`${labels.delete} ${category.name}`"
                    :disabled="busy !== null"
                    @click="handleDeleteCategory(category.categoryId)"
                  >
                    <Trash2 :size="15" aria-hidden="true" />
                  </Button>
                </div>
              </div>
            </li>
          </ul>
        </aside>

        <section class="qb-dish-panel" :aria-label="labels.menuTitle">
          <header class="qb-menu-section-header">
            <div>
              <h2>{{ labels.menuTitle }}</h2>
              <span>{{ items.length }}</span>
            </div>
            <Button
              type="button"
              class="qb-button qb-button--primary"
              data-variant="solid"
              :disabled="busy !== null || categories.length === 0"
              @click="openItemCreate()"
            >
              <Plus :size="15" aria-hidden="true" />
              <span>{{ labels.addDish }}</span>
            </Button>
          </header>

          <form
            v-if="showItemForm"
            class="qb-menu-form qb-menu-form--wide"
            @submit.prevent="submitNewItem"
          >
            <header class="qb-menu-form__header">
              <h3>{{ labels.addDish }}</h3>
              <Button
                type="button"
                class="qb-menu-icon-button"
                :title="labels.cancel"
                :aria-label="labels.cancel"
                :disabled="busy !== null"
                @click="resetItemCreate"
              >
                <X :size="15" aria-hidden="true" />
              </Button>
            </header>
            <div class="qb-menu-form__grid">
              <Field name="new-item-category">
                <FieldLabel>{{ labels.category }}</FieldLabel>
                <select v-model="newItem.categoryId" class="qb-native-select" required>
                  <option
                    v-for="category in orderedCategories"
                    :key="category.categoryId"
                    :value="String(category.categoryId)"
                  >
                    {{ category.name }}
                  </option>
                </select>
              </Field>
              <Field name="new-item-name">
                <FieldLabel>{{ labels.dishName }}</FieldLabel>
                <Input
                  v-model:value="newItem.name"
                  :maxlength="120"
                  :placeholder="labels.dishNamePlaceholder"
                  required
                />
              </Field>
              <Field name="new-item-price">
                <FieldLabel>{{ labels.price }}</FieldLabel>
                <Input
                  v-model:value="newItem.price"
                  type="number"
                  min="0.01"
                  max="99999999.99"
                  step="0.01"
                  required
                />
              </Field>
              <Field name="new-item-description" class="qb-menu-form__wide">
                <FieldLabel>{{ labels.dishDescription }}</FieldLabel>
                <Textarea
                  v-model:value="newItem.description"
                  :maxlength="500"
                  :placeholder="labels.dishDescriptionPlaceholder"
                />
              </Field>
            </div>
            <div class="qb-menu-form__footer">
              <div class="qb-availability-control">
                <span>{{ labels.availability }}</span>
                <QbBadge :tone="newItem.isAvailable ? 'success' : 'neutral'">
                  {{ newItem.isAvailable ? labels.available : labels.unavailable }}
                </QbBadge>
                <Switch
                  :checked="newItem.isAvailable"
                  :disabled="busy !== null"
                  :aria-label="labels.availability"
                  @checked-change="setDraftAvailability"
                >
                  <SwitchThumb />
                </Switch>
              </div>
              <div class="qb-menu-form__actions">
                <Button
                  type="submit"
                  class="qb-button qb-button--primary"
                  data-variant="solid"
                  :disabled="busy !== null"
                >
                  <LoaderCircle
                    v-if="isBusy('item:create')"
                    :size="15"
                    class="animate-spin motion-reduce:animate-none"
                    aria-hidden="true"
                  />
                  <Plus v-else :size="15" aria-hidden="true" />
                  <span>{{ labels.save }}</span>
                </Button>
                <Button
                  type="button"
                  class="qb-button"
                  :disabled="busy !== null"
                  @click="resetItemCreate"
                >
                  <X :size="15" aria-hidden="true" />
                  <span>{{ labels.cancel }}</span>
                </Button>
              </div>
            </div>
          </form>

          <div v-if="items.length === 0" class="qb-inline-state qb-menu-empty">
            <QbState
              kind="empty"
              :title="labels.emptyCategoriesTitle"
              :description="labels.emptyCategoriesDescription"
              :action-label="categories.length > 0 ? labels.addDish : undefined"
              @action="openItemCreate()"
            />
          </div>

          <div v-else class="qb-dish-groups">
            <section
              v-for="group in categoryGroups"
              :key="group.category.categoryId"
              class="qb-dish-group"
              :data-category-id="group.category.categoryId"
            >
              <header class="qb-dish-group__header">
                <h3>{{ group.category.name }}</h3>
                <span>{{ group.items.length }}</span>
                <Button
                  type="button"
                  class="qb-menu-icon-button"
                  :title="labels.addDish"
                  :aria-label="`${labels.addDish} ${group.category.name}`"
                  :disabled="busy !== null"
                  @click="openItemCreate(group.category.categoryId)"
                >
                  <Plus :size="15" aria-hidden="true" />
                </Button>
              </header>

              <p v-if="group.items.length === 0" class="qb-dish-group__empty">
                {{ labels.noDishes }}
              </p>

              <div v-else class="qb-dish-grid">
                <article
                  v-for="item in group.items"
                  :key="item.itemId"
                  class="qb-card qb-dish-card"
                  :data-item-id="item.itemId"
                >
                  <div class="qb-dish-media">
                    <img
                      v-if="itemImageUrl(item)"
                      :src="itemImageUrl(item) ?? undefined"
                      :alt="item.name"
                      loading="lazy"
                      @error="markImageFailed(item.imageUrl)"
                    />
                    <UtensilsCrossed v-else :size="25" aria-hidden="true" />
                    <label
                      class="qb-upload-control"
                      :title="
                        isBusy(`item:upload:${item.itemId}`)
                          ? labels.uploadingImage
                          : labels.uploadImage
                      "
                      :data-disabled="busy !== null ? 'true' : undefined"
                    >
                      <LoaderCircle
                        v-if="isBusy(`item:upload:${item.itemId}`)"
                        :size="16"
                        class="animate-spin motion-reduce:animate-none"
                        aria-hidden="true"
                      />
                      <ImageUp v-else :size="16" aria-hidden="true" />
                      <span class="qb-visually-hidden">{{ labels.uploadImage }}</span>
                      <input
                        type="file"
                        accept="image/jpeg,image/png,image/webp"
                        :disabled="busy !== null"
                        @change="uploadImage(item, $event)"
                      />
                    </label>
                  </div>

                  <form
                    v-if="editingItemId === item.itemId"
                    class="qb-dish-edit"
                    @submit.prevent="submitItemEdit"
                  >
                    <Field name="edit-item-name">
                      <FieldLabel>{{ labels.dishName }}</FieldLabel>
                      <Input v-model:value="itemEdit.name" :maxlength="120" required />
                    </Field>
                    <Field name="edit-item-description">
                      <FieldLabel>{{ labels.dishDescription }}</FieldLabel>
                      <Textarea v-model:value="itemEdit.description" :maxlength="500" />
                    </Field>
                    <div class="qb-menu-form__columns">
                      <Field name="edit-item-category">
                        <FieldLabel>{{ labels.category }}</FieldLabel>
                        <select v-model="itemEdit.categoryId" class="qb-native-select" required>
                          <option
                            v-for="category in orderedCategories"
                            :key="category.categoryId"
                            :value="String(category.categoryId)"
                          >
                            {{ category.name }}
                          </option>
                        </select>
                      </Field>
                      <Field name="edit-item-price">
                        <FieldLabel>{{ labels.price }}</FieldLabel>
                        <Input
                          v-model:value="itemEdit.price"
                          type="number"
                          min="0.01"
                          max="99999999.99"
                          step="0.01"
                          required
                        />
                      </Field>
                    </div>
                    <div class="qb-availability-control">
                      <span>{{ labels.availability }}</span>
                      <QbBadge :tone="itemEdit.isAvailable ? 'success' : 'neutral'">
                        {{ itemEdit.isAvailable ? labels.available : labels.unavailable }}
                      </QbBadge>
                      <Switch
                        :checked="itemEdit.isAvailable"
                        :disabled="busy !== null"
                        :aria-label="labels.availability"
                        @checked-change="setEditAvailability"
                      >
                        <SwitchThumb />
                      </Switch>
                    </div>
                    <div class="qb-menu-form__actions">
                      <Button
                        type="submit"
                        class="qb-button qb-button--primary"
                        data-variant="solid"
                        :disabled="busy !== null"
                      >
                        <LoaderCircle
                          v-if="isBusy(`item:update:${item.itemId}`)"
                          :size="15"
                          class="animate-spin motion-reduce:animate-none"
                          aria-hidden="true"
                        />
                        <Check v-else :size="15" aria-hidden="true" />
                        <span>{{ labels.save }}</span>
                      </Button>
                      <Button
                        type="button"
                        class="qb-button"
                        :disabled="busy !== null"
                        @click="resetItemEdit"
                      >
                        <X :size="15" aria-hidden="true" />
                        <span>{{ labels.cancel }}</span>
                      </Button>
                    </div>
                  </form>

                  <template v-else>
                    <div class="qb-dish-copy">
                      <header>
                        <h4>{{ item.name }}</h4>
                        <QbBadge :tone="item.isAvailable ? 'success' : 'neutral'">
                          {{ item.isAvailable ? labels.available : labels.unavailable }}
                        </QbBadge>
                      </header>
                      <p>{{ item.description || '—' }}</p>
                      <div class="qb-dish-copy__meta">
                        <strong>{{ formatMoney(item.price, locale) }}</strong>
                        <span>{{ categoryName(item.categoryId) }}</span>
                      </div>
                    </div>

                    <footer class="qb-dish-footer">
                      <div class="qb-dish-availability">
                        <span>{{ labels.availability }}</span>
                        <Switch
                          :checked="item.isAvailable"
                          :disabled="busy !== null"
                          :aria-label="`${labels.availability} ${item.name}`"
                          @checked-change="
                            (next, details) => changeAvailability(item, next, details)
                          "
                        >
                          <SwitchThumb />
                        </Switch>
                      </div>
                      <div class="qb-menu-row-actions">
                        <Button
                          type="button"
                          class="qb-menu-icon-button"
                          :title="labels.edit"
                          :aria-label="`${labels.edit} ${item.name}`"
                          :disabled="busy !== null"
                          @click="openItemEdit(item)"
                        >
                          <Pencil :size="15" aria-hidden="true" />
                        </Button>
                        <template v-if="confirmingItemId === item.itemId">
                          <Button
                            type="button"
                            class="qb-menu-icon-button qb-menu-icon-button--danger"
                            :title="labels.confirmDelete"
                            :aria-label="`${labels.confirmDelete} ${item.name}`"
                            :disabled="busy !== null"
                            @click="handleDeleteItem(item.itemId)"
                          >
                            <Check :size="15" aria-hidden="true" />
                          </Button>
                          <Button
                            type="button"
                            class="qb-menu-icon-button"
                            :title="labels.cancel"
                            :aria-label="`${labels.cancel} ${item.name}`"
                            :disabled="busy !== null"
                            @click="confirmingItemId = null"
                          >
                            <X :size="15" aria-hidden="true" />
                          </Button>
                        </template>
                        <Button
                          v-else
                          type="button"
                          class="qb-menu-icon-button"
                          :title="labels.delete"
                          :aria-label="`${labels.delete} ${item.name}`"
                          :disabled="busy !== null"
                          @click="handleDeleteItem(item.itemId)"
                        >
                          <Trash2 :size="15" aria-hidden="true" />
                        </Button>
                      </div>
                    </footer>
                  </template>
                </article>
              </div>
            </section>
          </div>
        </section>
      </div>
    </template>
  </section>
</template>

<style scoped>
.qb-menu-heading {
  align-items: flex-start;
}

.qb-toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 1rem;
  margin-block: 1.5rem 1rem;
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

.qb-loading-panel {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  color: #52675c;
  font-size: 0.875rem;
}

.qb-menu-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin: 0 0 1rem;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: var(--ui-background);
}

.qb-menu-stats > div {
  min-width: 0;
  padding: 0.8rem 1rem;
}

.qb-menu-stats > div + div {
  border-left: 1px solid var(--ui-border);
}

.qb-menu-stats dt {
  color: #65786e;
  font-size: 0.7rem;
  font-weight: 700;
  text-transform: uppercase;
}

.qb-menu-stats dd {
  margin: 0.15rem 0 0;
  color: var(--ui-foreground);
  font-size: 1.2rem;
  font-weight: 750;
  font-variant-numeric: tabular-nums;
}

.qb-alert {
  margin-bottom: 1rem;
}

.qb-menu-layout {
  display: grid;
  grid-template-columns: minmax(15rem, 19rem) minmax(0, 1fr);
  align-items: start;
  gap: 1.5rem;
}

.qb-category-panel {
  min-width: 0;
  padding-right: 1.5rem;
  border-right: 1px solid var(--ui-border);
}

.qb-dish-panel {
  min-width: 0;
}

.qb-menu-section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  min-height: 2.7rem;
  margin-bottom: 0.85rem;
}

.qb-menu-section-header > div {
  display: flex;
  align-items: baseline;
  gap: 0.45rem;
  min-width: 0;
}

.qb-menu-section-header h2 {
  margin: 0;
  font-size: 1rem;
}

.qb-menu-section-header > div > span {
  color: #65786e;
  font-size: 0.75rem;
  font-weight: 700;
}

.qb-menu-form {
  display: grid;
  gap: 0.8rem;
  padding: 0.9rem;
  margin-bottom: 0.9rem;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  background: #f7faf7;
}

.qb-menu-form--wide {
  padding: 1rem;
}

.qb-menu-form__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
}

.qb-menu-form__header h3 {
  margin: 0;
  font-size: 0.9rem;
}

.qb-menu-form__columns,
.qb-menu-form__grid {
  display: grid;
  gap: 0.75rem;
}

.qb-menu-form__columns {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.qb-menu-form__grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.qb-menu-form__wide {
  grid-column: 1 / -1;
}

.qb-menu-form :deep(input),
.qb-menu-form :deep(textarea) {
  width: 100%;
}

.qb-native-select {
  box-sizing: border-box;
  width: 100%;
  min-height: 2.55rem;
  padding: 0.48rem 0.6rem;
  border: 1px solid var(--ui-input);
  border-radius: var(--ui-radius);
  background: #ffffff;
  color: var(--ui-foreground);
  font: inherit;
  font-size: 0.84rem;
}

.qb-native-select:focus-visible {
  border-color: var(--ui-ring);
  outline: 2px solid rgb(31 122 92 / 22%);
  outline-offset: 1px;
}

.qb-menu-form__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.85rem;
}

.qb-menu-form__actions,
.qb-menu-row-actions {
  display: flex;
  align-items: center;
  gap: 0.35rem;
}

.qb-menu-form__actions {
  justify-content: flex-end;
}

.qb-category-list {
  display: grid;
  gap: 0.35rem;
  padding: 0;
  margin: 0;
  list-style: none;
}

.qb-category-list li[data-child='true'] {
  padding-left: 0.7rem;
  margin-left: 0.35rem;
  border-left: 2px solid #d9e5dd;
}

.qb-category-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.55rem;
  min-height: 3rem;
  padding: 0.45rem 0.5rem 0.45rem 0.65rem;
  border: 1px solid #dbe5de;
  border-radius: var(--ui-radius);
  background: var(--ui-background);
}

.qb-category-row__copy {
  display: grid;
  gap: 0.1rem;
  min-width: 0;
}

.qb-category-row__copy strong {
  overflow: hidden;
  font-size: 0.82rem;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.qb-category-row__copy span {
  color: #7b8c83;
  font-size: 0.68rem;
}

.qb-category-edit {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 4.75rem auto auto;
  align-items: center;
  gap: 0.3rem;
}

.qb-category-edit :deep(input) {
  width: 100%;
  min-width: 0;
}

.qb-menu-icon-button {
  display: inline-grid;
  flex: 0 0 auto;
  place-items: center;
  width: 2.08rem;
  min-width: 2.08rem;
  height: 2.08rem;
  min-height: 2.08rem;
  padding: 0;
  border: 1px solid #cfdcd3;
  border-radius: var(--ui-radius);
  background: var(--ui-background);
  color: #4c6257;
}

.qb-menu-icon-button--primary {
  border-color: var(--ui-primary);
  background: var(--ui-primary);
  color: var(--ui-primary-foreground);
}

.qb-menu-icon-button--danger {
  border-color: #b74d3e;
  background: #b74d3e;
  color: #ffffff;
}

.qb-menu-icon-button:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.qb-menu-category-empty {
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
}

.qb-menu-category-empty :deep(.qb-state) {
  padding: 1.15rem;
}

.qb-dish-groups {
  display: grid;
  gap: 1.2rem;
}

.qb-dish-group {
  min-width: 0;
}

.qb-dish-group__header {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  padding-bottom: 0.45rem;
  margin-bottom: 0.7rem;
  border-bottom: 1px solid var(--ui-border);
}

.qb-dish-group__header h3 {
  margin: 0;
  font-size: 0.88rem;
}

.qb-dish-group__header > span {
  flex: 1 1 auto;
  color: #71837a;
  font-size: 0.7rem;
  font-weight: 700;
}

.qb-dish-group__empty {
  padding: 0.75rem;
  margin: 0;
  border: 1px dashed #cedbd2;
  border-radius: var(--ui-radius);
  color: #71837a;
  font-size: 0.78rem;
}

.qb-dish-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 18.5rem), 1fr));
  gap: 0.85rem;
}

.qb-dish-card {
  display: flex;
  flex-direction: column;
  gap: 0.8rem;
  min-width: 0;
  padding: 0.85rem;
}

.qb-dish-media {
  position: relative;
  display: grid;
  place-items: center;
  width: 100%;
  aspect-ratio: 4 / 3;
  overflow: hidden;
  border-radius: calc(var(--ui-radius) - 0.1rem);
  background: #e9f0ea;
  color: #7a8d82;
}

.qb-dish-media > img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.qb-upload-control {
  position: absolute;
  right: 0.55rem;
  bottom: 0.55rem;
  display: grid;
  place-items: center;
  width: 2.3rem;
  height: 2.3rem;
  border: 1px solid rgb(255 255 255 / 78%);
  border-radius: var(--ui-radius);
  background: #1f7a5c;
  color: #ffffff;
  box-shadow: 0 4px 14px rgb(20 33 28 / 24%);
  cursor: pointer;
}

.qb-upload-control:focus-within {
  outline: 3px solid rgb(255 213 79 / 80%);
  outline-offset: 2px;
}

.qb-upload-control[data-disabled='true'] {
  cursor: not-allowed;
  opacity: 0.55;
}

.qb-upload-control input {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  opacity: 0;
  clip-path: inset(50%);
}

.qb-visually-hidden {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}

.qb-dish-copy {
  display: grid;
  gap: 0.45rem;
  min-width: 0;
}

.qb-dish-copy header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.55rem;
}

.qb-dish-copy h4 {
  margin: 0;
  font-size: 0.9rem;
  line-height: 1.4;
  overflow-wrap: anywhere;
}

.qb-dish-copy p {
  min-height: 2.35em;
  margin: 0;
  color: #65786e;
  font-size: 0.76rem;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.qb-dish-copy__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.65rem;
}

.qb-dish-copy__meta strong {
  color: #283c32;
  font-size: 0.88rem;
  font-variant-numeric: tabular-nums;
}

.qb-dish-copy__meta span {
  overflow: hidden;
  color: #71837a;
  font-size: 0.7rem;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.qb-dish-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.55rem;
  padding-top: 0.65rem;
  margin-top: auto;
  border-top: 1px solid var(--ui-border);
}

.qb-dish-availability,
.qb-availability-control {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  color: #5f7368;
  font-size: 0.72rem;
}

.qb-dish-edit {
  display: grid;
  gap: 0.7rem;
}

.qb-dish-edit :deep(input),
.qb-dish-edit :deep(textarea) {
  width: 100%;
}

.qb-menu-empty {
  margin-top: 0.5rem;
}

@media (max-width: 900px) {
  .qb-menu-layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .qb-category-panel {
    padding-right: 0;
    padding-bottom: 1.25rem;
    border-right: 0;
    border-bottom: 1px solid var(--ui-border);
  }

  .qb-category-list {
    grid-template-columns: repeat(auto-fill, minmax(min(100%, 15rem), 1fr));
  }
}

@media (max-width: 639px) {
  .qb-toolbar,
  .qb-menu-form__footer {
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

  .qb-menu-stats > div {
    padding: 0.65rem 0.7rem;
  }

  .qb-menu-stats dt {
    font-size: 0.62rem;
  }

  .qb-menu-form__columns,
  .qb-menu-form__grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .qb-menu-form__wide {
    grid-column: auto;
  }

  .qb-menu-section-header {
    align-items: flex-start;
    flex-wrap: wrap;
  }

  .qb-availability-control {
    flex-wrap: wrap;
  }
}
</style>
