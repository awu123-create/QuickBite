import type {
  Cart,
  CartItemQuantityRequest,
  CreateOrderRequest,
  CustomerAddress,
  CustomerAddressCreateRequest,
  CustomerAddressUpdateRequest,
  CustomerOrderDetail,
  PayOrderRequest,
  StoreMenu,
  StoreSummary,
} from '@/shared/api/generated/models'
import {
  listCustomerAddresses,
  createCustomerAddress,
  deleteCustomerAddress,
  updateCustomerAddress,
} from '@/shared/api/generated/endpoints/customer-addresses/customer-addresses'
import {
  deleteCartItem,
  getCart,
  setCartItemQuantity,
} from '@/shared/api/generated/endpoints/cart/cart'
import {
  cancelOrder,
  createOrder,
  getCustomerOrder,
  payOrder,
} from '@/shared/api/generated/endpoints/customer-orders/customer-orders'
import {
  getStoreMenu,
  searchStores,
} from '@/shared/api/generated/endpoints/store-catalog/store-catalog'

export async function fetchStores(
  params: { city?: string; keyword?: string },
  signal?: AbortSignal,
): Promise<StoreSummary[]> {
  const response = await searchStores(params, { signal })
  return response.data
}

export async function fetchStoreMenu(storeId: number, signal?: AbortSignal): Promise<StoreMenu> {
  const response = await getStoreMenu(storeId, { signal })
  return response.data
}

export async function fetchCart(storeId: number, signal?: AbortSignal): Promise<Cart> {
  const response = await getCart({ storeId }, { signal })
  return response.data
}

export async function saveCartItem(itemId: number, quantity: number): Promise<Cart> {
  const request: CartItemQuantityRequest = { quantity }
  const response = await setCartItemQuantity(itemId, request)
  return response.data
}

export async function removeCartItem(itemId: number): Promise<Cart> {
  const response = await deleteCartItem(itemId)
  return response.data
}

export async function fetchAddresses(signal?: AbortSignal): Promise<CustomerAddress[]> {
  const response = await listCustomerAddresses({ signal })
  return response.data
}

export async function saveAddress(request: CustomerAddressCreateRequest): Promise<CustomerAddress> {
  const response = await createCustomerAddress(request)
  return response.data
}

export async function saveAddressUpdate(
  addressId: number,
  request: CustomerAddressUpdateRequest,
): Promise<CustomerAddress> {
  const response = await updateCustomerAddress(addressId, request)
  return response.data
}

export async function removeAddress(addressId: number): Promise<CustomerAddress[]> {
  const response = await deleteCustomerAddress(addressId)
  return response.data
}

export async function submitOrder(request: CreateOrderRequest): Promise<CustomerOrderDetail> {
  const response = await createOrder(request)
  return response.data
}

export async function fetchOrderDetail(
  orderId: number,
  signal?: AbortSignal,
): Promise<CustomerOrderDetail> {
  const response = await getCustomerOrder(orderId, { signal })
  return response.data
}

export async function submitPayment(
  orderId: number,
  request: PayOrderRequest,
): Promise<CustomerOrderDetail> {
  const response = await payOrder(orderId, request)
  return response.data
}

export async function submitCancellation(orderId: number): Promise<CustomerOrderDetail> {
  const response = await cancelOrder(orderId)
  return response.data
}
