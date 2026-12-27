import type { FileUpload, Review, ReviewCreateRequest } from '@/shared/api/generated/models'
import { MediaPurpose } from '@/shared/api/generated/models/mediaPurpose'
import { uploadFile } from '@/shared/api/generated/endpoints/media/media'
import { createReview } from '@/shared/api/generated/endpoints/reviews/reviews'

export async function submitOrderReview(
  orderId: number,
  request: ReviewCreateRequest,
): Promise<Review> {
  const response = await createReview(orderId, request)
  return response.data
}

export async function uploadReviewImage(file: File): Promise<FileUpload> {
  const response = await uploadFile(
    { file },
    {
      purpose: MediaPurpose.REVIEW,
    },
  )
  return response.data
}
