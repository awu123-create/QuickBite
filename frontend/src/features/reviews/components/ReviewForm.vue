<script setup lang="ts">
import { ApiRequestError } from '@/shared/api/request'
import type { Review } from '@/shared/api/generated/models'
import { formatDateTime } from '@/shared/format'
import { locale } from '@/shared/i18n'
import { MAX_REVIEW_IMAGES, validateMediaImage } from '@/shared/media'
import { QbState } from '@/shared/ui'
import { Button } from '@ui-sdk/vue/button'
import { Field, FieldDescription, FieldError, FieldLabel } from '@ui-sdk/vue/field'
import { Rating, RatingItem } from '@ui-sdk/vue/rating'
import { Textarea } from '@ui-sdk/vue/textarea'
import { useQueryClient } from '@tanstack/vue-query'
import { ImagePlus, LoaderCircle, Star, X } from '@lucide/vue'
import { computed, ref } from 'vue'
import { uploadReviewImage } from '../api'
import { reviewLabels } from '../labels'
import { submitReviewCommand } from '../queries'

const props = defineProps<{
  orderId: number
  canReview: boolean
  reviewSubmitted: boolean
}>()

const emit = defineEmits<{
  submitted: [review: Review, submittedAt: string]
  'sign-in': []
}>()

const labels = computed(() => reviewLabels[locale.value])
const queryClient = useQueryClient()
const rating = ref<number | null>(null)
const comment = ref('')
const pending = ref(false)
const errorMessage = ref('')
const successMessage = ref('')
const localSubmittedAt = ref<string | null>(null)
const uploadedImages = ref<Array<{ path: string; url: string }>>([])
const uploadingPhotos = ref(false)
const uploadedPhotoCount = ref(0)
const uploadingPhotoTotal = ref(0)
const photoError = ref('')

const submitted = computed(() => props.reviewSubmitted || localSubmittedAt.value !== null)
const showForm = computed(() => props.canReview && !submitted.value)

async function submitReview(): Promise<void> {
  if (pending.value || uploadingPhotos.value || submitted.value) return
  errorMessage.value = ''
  successMessage.value = ''

  if (rating.value === null) {
    errorMessage.value = labels.value.ratingRequired
    return
  }

  pending.value = true
  const imageUrls = uploadedImages.value.map((image) => image.path)
  try {
    const review = await submitReviewCommand(queryClient, props.orderId, {
      rating: rating.value,
      comment: comment.value.trim() || null,
      imageUrls,
    })
    localSubmittedAt.value = review.createdAt
    successMessage.value = labels.value.success
    emit('submitted', review, review.createdAt)
  } catch (error) {
    if (error instanceof ApiRequestError && error.status === 401) {
      emit('sign-in')
    } else if (error instanceof ApiRequestError && error.status === 409) {
      localSubmittedAt.value = new Date().toISOString()
      errorMessage.value = labels.value.alreadySubmitted
      emit(
        'submitted',
        {
          orderId: props.orderId,
          rating: rating.value,
          comment: comment.value.trim() || null,
          imageUrls,
          createdAt: localSubmittedAt.value,
        },
        localSubmittedAt.value,
      )
    } else {
      errorMessage.value = labels.value.failed
    }
  } finally {
    pending.value = false
  }
}

async function selectPhotos(event: Event): Promise<void> {
  const input = event.target
  if (!(input instanceof HTMLInputElement)) return
  const files = Array.from(input.files ?? [])
  input.value = ''
  photoError.value = ''
  if (files.length === 0 || uploadingPhotos.value) return

  if (uploadedImages.value.length + files.length > MAX_REVIEW_IMAGES) {
    photoError.value = labels.value.photoLimit
    return
  }
  for (const file of files) {
    const invalid = validateMediaImage(file)
    if (invalid === 'type') {
      photoError.value = labels.value.photoInvalidType
      return
    }
    if (invalid === 'size') {
      photoError.value = labels.value.photoTooLarge
      return
    }
  }

  uploadingPhotos.value = true
  uploadingPhotoTotal.value = files.length
  uploadedPhotoCount.value = 0
  try {
    for (const file of files) {
      try {
        const uploaded = await uploadReviewImage(file)
        uploadedImages.value.push({ path: uploaded.path, url: uploaded.url })
      } catch (error) {
        if (error instanceof ApiRequestError && error.status === 401) {
          emit('sign-in')
        } else if (error instanceof ApiRequestError && error.status === 400) {
          photoError.value = labels.value.photoInvalidType
        } else {
          photoError.value = labels.value.photoUploadFailed
        }
        break
      } finally {
        uploadedPhotoCount.value += 1
      }
    }
  } finally {
    uploadingPhotos.value = false
  }
}

function removePhoto(index: number): void {
  uploadedImages.value.splice(index, 1)
  photoError.value = ''
}
</script>

<template>
  <div v-if="submitted" class="qb-card qb-review-submitted">
    <QbState
      kind="empty"
      :title="labels.success"
      :description="localSubmittedAt ? formatDateTime(localSubmittedAt, locale) : undefined"
    />
  </div>

  <div v-else-if="!canReview" class="qb-card qb-review-submitted">
    <QbState kind="empty" :title="labels.unavailable" />
  </div>

  <form v-else-if="showForm" class="qb-card qb-form-stack" @submit.prevent="submitReview">
    <header>
      <p class="qb-eyebrow">{{ labels.title }}</p>
      <h2 class="qb-review__title">{{ labels.title }}</h2>
      <p class="qb-review__subtitle">{{ labels.subtitle }}</p>
    </header>

    <Field
      name="review-rating"
      :invalid="errorMessage === labels.ratingRequired ? true : undefined"
    >
      <FieldLabel>{{ labels.rating }}</FieldLabel>
      <Rating v-model:value="rating" :aria-label="labels.ratingLabel" :max="5" required>
        <RatingItem v-slot="{ state }">
          <Star :size="25" :fill="state.fill === 1 ? 'currentColor' : 'none'" aria-hidden="true" />
        </RatingItem>
      </Rating>
      <FieldError match="valueMissing">{{ labels.ratingRequired }}</FieldError>
    </Field>

    <Field name="review-comment">
      <FieldLabel>
        {{ labels.comment }}
        <span class="qb-field-hint">{{ labels.optional }}</span>
      </FieldLabel>
      <Textarea
        v-model:value="comment"
        auto-resize
        :maxlength="500"
        :placeholder="labels.commentPlaceholder"
      />
      <FieldDescription>{{ comment.length }} {{ labels.commentCount }}</FieldDescription>
    </Field>

    <Field name="review-photos">
      <FieldLabel>
        {{ labels.photos }}
        <span class="qb-field-hint">{{ uploadedImages.length }}/{{ MAX_REVIEW_IMAGES }}</span>
      </FieldLabel>
      <div>
        <label class="qb-review-photo-upload" :data-disabled="uploadingPhotos ? 'true' : undefined">
          <LoaderCircle
            v-if="uploadingPhotos"
            :size="16"
            class="animate-spin motion-reduce:animate-none"
            aria-hidden="true"
          />
          <ImagePlus v-else :size="16" aria-hidden="true" />
          <span>
            {{
              uploadingPhotos
                ? labels.uploadingPhotos + ' ' + uploadedPhotoCount + '/' + uploadingPhotoTotal
                : labels.addPhotos
            }}
          </span>
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            multiple
            :disabled="uploadingPhotos"
            @change="selectPhotos"
          />
        </label>
        <p v-if="photoError" class="qb-field-error" role="alert">{{ photoError }}</p>
      </div>
      <ul v-if="uploadedImages.length > 0" class="qb-review-photo-list">
        <li v-for="(image, index) in uploadedImages" :key="image.path">
          <img :src="image.url" :alt="`${labels.photos} ${index + 1}`" loading="lazy" />
          <Button
            type="button"
            class="qb-review-photo-remove"
            :title="labels.removePhoto"
            :aria-label="`${labels.removePhoto} ${index + 1}`"
            :disabled="uploadingPhotos"
            @click="removePhoto(index)"
          >
            <X :size="14" aria-hidden="true" />
          </Button>
        </li>
      </ul>
    </Field>

    <p v-if="errorMessage" class="qb-alert qb-alert--danger" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage && !submitted" class="qb-alert qb-alert--success" role="status">
      {{ successMessage }}
    </p>

    <div>
      <Button
        type="submit"
        class="qb-button qb-button--primary"
        data-variant="solid"
        :disabled="pending || uploadingPhotos"
      >
        <LoaderCircle
          v-if="pending"
          :size="16"
          class="animate-spin motion-reduce:animate-none"
          aria-hidden="true"
        />
        <Star v-else :size="16" aria-hidden="true" />
        <span>{{ pending ? labels.submitting : labels.submit }}</span>
      </Button>
    </div>
  </form>
</template>

<style scoped>
.qb-review__title {
  margin: 0.25rem 0 0;
  font-size: 1.05rem;
}

.qb-review__subtitle {
  margin: 0.35rem 0 0;
  color: #52675c;
  font-size: 0.85rem;
  line-height: 1.6;
}

.qb-review-submitted :deep(.qb-state) {
  padding: 1rem 0;
}

:deep([data-slot='rating']) {
  display: flex;
  width: fit-content;
  gap: 0.15rem;
}

:deep([data-slot='rating-item']) {
  cursor: pointer;
  color: #bcc9c1;
}

:deep([data-slot='rating-item'][data-filled]),
:deep([data-slot='rating-item'][data-highlighted]) {
  color: #b56b08;
}

:deep([data-slot='rating-item'][data-disabled]) {
  cursor: not-allowed;
  opacity: 0.55;
}

.qb-review-photo-upload {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
  min-height: 2.4rem;
  padding: 0.45rem 0.7rem;
  border: 1px solid #b8c9be;
  border-radius: var(--ui-radius);
  background: #f7faf7;
  color: #315345;
  font-size: 0.8rem;
  font-weight: 650;
  cursor: pointer;
}

.qb-review-photo-upload:focus-within {
  outline: 2px solid rgb(31 122 92 / 28%);
  outline-offset: 1px;
}

.qb-review-photo-upload[data-disabled='true'] {
  cursor: wait;
  opacity: 0.65;
}

.qb-review-photo-upload input {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  opacity: 0;
  clip-path: inset(50%);
}

.qb-review-photo-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(5rem, 1fr));
  gap: 0.55rem;
  padding: 0;
  margin: 0.75rem 0 0;
  list-style: none;
}

.qb-review-photo-list li {
  position: relative;
  min-width: 0;
  aspect-ratio: 1;
}

.qb-review-photo-list img {
  width: 100%;
  height: 100%;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius);
  object-fit: cover;
}

.qb-review-photo-remove {
  position: absolute;
  top: 0.25rem;
  right: 0.25rem;
  display: grid;
  place-items: center;
  width: 1.75rem;
  height: 1.75rem;
  padding: 0;
  border: 1px solid rgb(255 255 255 / 84%);
  border-radius: 999px;
  background: rgb(32 46 38 / 82%);
  color: #ffffff;
}

.qb-review-photo-remove:disabled {
  opacity: 0.5;
}
</style>
