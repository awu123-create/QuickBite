import type { Locale } from '@/shared/i18n'

export interface ReviewLabels {
  title: string
  subtitle: string
  rating: string
  ratingRequired: string
  ratingLabel: string
  comment: string
  commentPlaceholder: string
  commentCount: string
  optional: string
  submit: string
  submitting: string
  success: string
  alreadySubmitted: string
  unavailable: string
  failed: string
  signedInRequired: string
  photos: string
  addPhotos: string
  uploadingPhotos: string
  photoLimit: string
  photoInvalidType: string
  photoTooLarge: string
  photoUploadFailed: string
  removePhoto: string
}

export const reviewLabels: Record<Locale, ReviewLabels> = {
  en: {
    title: 'Rate this order',
    subtitle: 'Share a score and a short note with the merchant.',
    rating: 'Rating',
    ratingRequired: 'Choose a rating from 1 to 5 stars.',
    ratingLabel: 'Order rating',
    comment: 'Comment',
    commentPlaceholder: 'What stood out about the food or delivery?',
    commentCount: 'characters',
    optional: 'Optional',
    submit: 'Submit review',
    submitting: 'Submitting review...',
    success: 'Review submitted. Thank you.',
    alreadySubmitted: 'This order already has a review.',
    unavailable: 'Reviews can be submitted after the order is delivered.',
    failed: 'The review could not be submitted. Try again.',
    signedInRequired: 'Sign in as the order customer to submit a review.',
    photos: 'Photos',
    addPhotos: 'Add photos',
    uploadingPhotos: 'Uploading photos...',
    photoLimit: 'You can attach up to 6 photos to a review.',
    photoInvalidType: 'Only JPEG, PNG, and WebP photos are allowed.',
    photoTooLarge: 'Each photo must be at most 5 MB.',
    photoUploadFailed: 'The photos could not be uploaded. Try again.',
    removePhoto: 'Remove photo',
  },
  zh: {
    title: '评价本单',
    subtitle: '向商家提交星级评分和简短文字反馈。',
    rating: '星级评分',
    ratingRequired: '请选择 1 至 5 星评分。',
    ratingLabel: '订单评分',
    comment: '文字评价',
    commentPlaceholder: '餐品、包装或配送体验如何？',
    commentCount: '字',
    optional: '选填',
    submit: '提交评价',
    submitting: '正在提交评价...',
    success: '评价已提交，感谢反馈。',
    alreadySubmitted: '该订单已经提交过评价。',
    unavailable: '订单送达后才可以提交评价。',
    failed: '评价提交失败，请重试。',
    signedInRequired: '请使用订单所属顾客账号登录后评价。',
    photos: '晒图',
    addPhotos: '添加图片',
    uploadingPhotos: '正在上传图片...',
    photoLimit: '每条评价最多上传 6 张图片。',
    photoInvalidType: '仅支持 JPEG、PNG 和 WebP 图片。',
    photoTooLarge: '每张图片不能超过 5 MB。',
    photoUploadFailed: '图片上传失败，请重试。',
    removePhoto: '移除图片',
  },
}
