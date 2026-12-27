import type {
  Cart,
  CreateOrderRequest,
  CustomerAddress,
  CustomerAddressCreateRequest,
  CustomerOrderDetail,
  PayOrderRequest,
} from '@/shared/api/generated/models'
import type { QueryClient } from '@tanstack/vue-query'
import {
  removeAddress,
  removeCartItem,
  saveAddress,
  saveAddressUpdate,
  saveCartItem,
  submitOrder,
  submitPayment,
} from './api'
import { orderingQueryKeys } from './queries'

export async function saveCartItemCommand(
  queryClient: QueryClient,
  itemId: number,
  quantity: number,
): Promise<Cart> {
  const cart = await saveCartItem(itemId, quantity)
  queryClient.setQueryData(orderingQueryKeys.cart(cart.storeId), cart)
  return cart
}

export async function removeCartItemCommand(
  queryClient: QueryClient,
  itemId: number,
): Promise<Cart> {
  const cart = await removeCartItem(itemId)
  queryClient.setQueryData(orderingQueryKeys.cart(cart.storeId), cart)
  return cart
}

export async function createAddressCommand(
  queryClient: QueryClient,
  request: CustomerAddressCreateRequest,
): Promise<CustomerAddress> {
  const address = await saveAddress(request)
  await queryClient.invalidateQueries({ queryKey: orderingQueryKeys.addresses })
  return address
}

export async function setDefaultAddressCommand(
  queryClient: QueryClient,
  addressId: number,
): Promise<CustomerAddress> {
  const address = await saveAddressUpdate(addressId, { isDefault: true })
  await queryClient.invalidateQueries({ queryKey: orderingQueryKeys.addresses })
  return address
}

export async function deleteAddressCommand(
  queryClient: QueryClient,
  addressId: number,
): Promise<CustomerAddress[]> {
  const addresses = await removeAddress(addressId)
  queryClient.setQueryData(orderingQueryKeys.addresses, addresses)
  return addresses
}

export async function createOrderCommand(
  queryClient: QueryClient,
  request: CreateOrderRequest,
): Promise<CustomerOrderDetail> {
  const order = await submitOrder(request)
  queryClient.setQueryData(orderingQueryKeys.order(order.orderId), order)
  await queryClient.invalidateQueries({ queryKey: orderingQueryKeys.cart(request.storeId) })
  return order
}

export async function payOrderCommand(
  queryClient: QueryClient,
  orderId: number,
  request: PayOrderRequest,
): Promise<CustomerOrderDetail> {
  const order = await submitPayment(orderId, request)
  queryClient.setQueryData(orderingQueryKeys.order(orderId), order)
  return order
}
