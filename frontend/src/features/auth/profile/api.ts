import type {
  AuthProfileUpdateRequest,
  AuthUser,
  CustomerAddress,
  CustomerAddressCreateRequest,
  CustomerAddressUpdateRequest,
} from '@/shared/api/generated/models'
import { updateCurrentUser } from '@/shared/api/generated/endpoints/auth/auth'
import {
  createCustomerAddress,
  deleteCustomerAddress,
  listCustomerAddresses,
  updateCustomerAddress,
} from '@/shared/api/generated/endpoints/customer-addresses/customer-addresses'

export async function updateProfile(request: AuthProfileUpdateRequest): Promise<AuthUser> {
  const response = await updateCurrentUser(request)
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
