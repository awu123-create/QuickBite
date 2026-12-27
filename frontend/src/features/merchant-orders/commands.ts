import type { MerchantOrder, MerchantOrderFilterStatus } from '@/shared/api/generated/models'
import {
  acceptMerchantOrder,
  readyMerchantOrder,
} from '@/shared/api/generated/endpoints/merchant-orders/merchant-orders'
import type { QueryClient } from '@tanstack/vue-query'
import { merchantOrderKeys, refreshMerchantOrdersSnapshot } from './queries'

async function syncAfterMutation(
  queryClient: QueryClient,
  storeId: number,
  status: MerchantOrderFilterStatus | null,
): Promise<void> {
  await queryClient.invalidateQueries({ queryKey: merchantOrderKeys.store(storeId) })
  await refreshMerchantOrdersSnapshot(queryClient, storeId, status)
}

export async function acceptMerchantOrderCommand(
  queryClient: QueryClient,
  storeId: number,
  orderId: number,
  status: MerchantOrderFilterStatus | null,
): Promise<MerchantOrder> {
  const order = (await acceptMerchantOrder(storeId, orderId)).data
  await syncAfterMutation(queryClient, storeId, status)
  return order
}

export async function readyMerchantOrderCommand(
  queryClient: QueryClient,
  storeId: number,
  orderId: number,
  status: MerchantOrderFilterStatus | null,
): Promise<MerchantOrder> {
  const order = (await readyMerchantOrder(storeId, orderId)).data
  await syncAfterMutation(queryClient, storeId, status)
  return order
}
