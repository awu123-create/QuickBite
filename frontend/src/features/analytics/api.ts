import type { MerchantAnalyticsSnapshot } from '@/shared/api/generated/models'
import { getMerchantAnalytics } from '@/shared/api/generated/endpoints/merchant-analytics/merchant-analytics'

export async function fetchMerchantAnalytics(
  storeId: number,
  signal?: AbortSignal,
): Promise<MerchantAnalyticsSnapshot> {
  const response = await getMerchantAnalytics(storeId, { signal })
  return response.data
}
