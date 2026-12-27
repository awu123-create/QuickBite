import type {
  AuthProfileUpdateRequest,
  AuthUser,
  CustomerAddress,
  CustomerAddressCreateRequest,
  CustomerAddressUpdateRequest,
} from '@/shared/api/generated/models'
import type { QueryClient } from '@tanstack/vue-query'
import { authQueryKeys } from '../queries'
import { removeAddress, saveAddress, saveAddressUpdate, updateProfile } from './api'
import { profileQueryKeys } from './queries'

export async function saveProfileCommand(
  queryClient: QueryClient,
  request: AuthProfileUpdateRequest,
): Promise<AuthUser> {
  const user = await updateProfile(request)
  queryClient.setQueryData(authQueryKeys.current, user)
  return user
}

export async function createAddressCommand(
  queryClient: QueryClient,
  request: CustomerAddressCreateRequest,
): Promise<CustomerAddress> {
  const address = await saveAddress(request)
  await queryClient.invalidateQueries({ queryKey: profileQueryKeys.addresses })
  return address
}

export async function updateAddressCommand(
  queryClient: QueryClient,
  addressId: number,
  request: CustomerAddressUpdateRequest,
): Promise<CustomerAddress> {
  const address = await saveAddressUpdate(addressId, request)
  await queryClient.invalidateQueries({ queryKey: profileQueryKeys.addresses })
  return address
}

export async function deleteAddressCommand(
  queryClient: QueryClient,
  addressId: number,
): Promise<CustomerAddress[]> {
  const remaining = await removeAddress(addressId)
  queryClient.setQueryData(profileQueryKeys.addresses, remaining)
  return remaining
}
