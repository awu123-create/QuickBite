import type { CustomerOrderDetail, CustomerOrderSummary } from '@/shared/api/generated/models'
import {
  cancelOrder,
  listCustomerOrders,
} from '@/shared/api/generated/endpoints/customer-orders/customer-orders'

export async function fetchCustomerOrders(signal?: AbortSignal): Promise<CustomerOrderSummary[]> {
  const response = await listCustomerOrders({ signal })
  return response.data
}

export async function cancelCustomerOrder(orderId: number): Promise<CustomerOrderDetail> {
  const response = await cancelOrder(orderId)
  return response.data
}
