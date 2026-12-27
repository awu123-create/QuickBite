import type { CustomerOrderSummary } from '@/shared/api/generated/models'
import { listCustomerOrders } from '@/shared/api/generated/endpoints/customer-orders/customer-orders'
import { useQuery } from '@tanstack/vue-query'

export const customerOrderKeys = {
  all: ['customer-orders'] as const,
}

export function useCustomerOrdersQuery() {
  return useQuery<CustomerOrderSummary[]>({
    queryKey: customerOrderKeys.all,
    queryFn: async ({ signal }) => (await listCustomerOrders({ signal })).data,
    staleTime: 0,
    refetchOnMount: 'always',
  })
}
