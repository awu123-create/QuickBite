import type {
  Cart,
  CreateOrderRequest,
  CustomerAddress,
  CustomerAddressCreateRequest,
  CustomerOrderDetail,
  PayOrderRequest,
} from '@/shared/api/generated/models'
import {
  createCustomerAddress,
  deleteCustomerAddress,
  updateCustomerAddress,
} from '@/shared/api/generated/endpoints/customer-addresses/customer-addresses'
import {
  clearCart,
  deleteCartItem,
  setCartItemQuantity,
} from '@/shared/api/generated/endpoints/cart/cart'
import {
  createOrder,
  payOrder,
} from '@/shared/api/generated/endpoints/customer-orders/customer-orders'
import type { QueryClient } from '@tanstack/vue-query'
import { orderingQueryKeys } from './queries'

export async function saveCartItemCommand(
  queryClient: QueryClient,
  itemId: number,
  quantity: number,
): Promise<Cart> {
  const cart = (await setCartItemQuantity(itemId, { quantity })).data
  queryClient.setQueryData(orderingQueryKeys.cart(cart.storeId), cart)
  return cart
}

export async function removeCartItemCommand(
  queryClient: QueryClient,
  itemId: number,
): Promise<Cart> {
  const cart = (await deleteCartItem(itemId)).data
  queryClient.setQueryData(orderingQueryKeys.cart(cart.storeId), cart)
  return cart
}

export async function clearCartCommand(queryClient: QueryClient, storeId: number): Promise<Cart> {
  const cart = (await clearCart({ storeId })).data
  queryClient.setQueryData(orderingQueryKeys.cart(storeId), cart)
  await queryClient.invalidateQueries({ queryKey: orderingQueryKeys.checkoutPreview(storeId) })
  return cart
}

export async function createAddressCommand(
  queryClient: QueryClient,
  request: CustomerAddressCreateRequest,
): Promise<CustomerAddress> {
  const address = (await createCustomerAddress(request)).data
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: orderingQueryKeys.addresses }),
    queryClient.invalidateQueries({ queryKey: orderingQueryKeys.checkoutPreviewRoot }),
  ])
  return address
}

export async function setDefaultAddressCommand(
  queryClient: QueryClient,
  addressId: number,
): Promise<CustomerAddress> {
  const address = (await updateCustomerAddress(addressId, { isDefault: true })).data
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: orderingQueryKeys.addresses }),
    queryClient.invalidateQueries({ queryKey: orderingQueryKeys.checkoutPreviewRoot }),
  ])
  return address
}

export async function deleteAddressCommand(
  queryClient: QueryClient,
  addressId: number,
): Promise<CustomerAddress[]> {
  const addresses = (await deleteCustomerAddress(addressId)).data
  queryClient.setQueryData(orderingQueryKeys.addresses, addresses)
  await queryClient.invalidateQueries({ queryKey: orderingQueryKeys.checkoutPreviewRoot })
  return addresses
}

export async function createOrderCommand(
  queryClient: QueryClient,
  request: CreateOrderRequest,
): Promise<CustomerOrderDetail> {
  const order = (await createOrder(request)).data
  queryClient.setQueryData(orderingQueryKeys.order(order.orderId), order)
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: orderingQueryKeys.cart(request.storeId) }),
    queryClient.invalidateQueries({ queryKey: orderingQueryKeys.checkoutPreview(request.storeId) }),
  ])
  return order
}

export async function payOrderCommand(
  queryClient: QueryClient,
  orderId: number,
  request: PayOrderRequest,
): Promise<CustomerOrderDetail> {
  const order = (await payOrder(orderId, request)).data
  queryClient.setQueryData(orderingQueryKeys.order(orderId), order)
  return order
}
