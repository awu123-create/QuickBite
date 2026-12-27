import type { CourierProfile, DeliveryState, VehicleType } from '@/shared/api/generated/models'
import {
  claimDelivery,
  deliverDelivery,
  pickupDelivery,
  updateCourierProfile,
} from '@/shared/api/generated/endpoints/courier/courier'
import type { QueryClient } from '@tanstack/vue-query'
import { courierQueryKeys, refreshCourierSnapshots } from './queries'

export async function updateCourierProfileCommand(
  queryClient: QueryClient,
  vehicleType?: VehicleType,
  isAvailable?: boolean,
): Promise<CourierProfile> {
  const profile = (
    await updateCourierProfile({
      ...(vehicleType === undefined ? {} : { vehicleType }),
      ...(isAvailable === undefined ? {} : { isAvailable }),
    })
  ).data
  queryClient.setQueryData(courierQueryKeys.profile, profile)
  return profile
}

export async function claimDeliveryCommand(
  queryClient: QueryClient,
  orderId: number,
): Promise<DeliveryState> {
  const state = (await claimDelivery(orderId)).data
  await refreshCourierSnapshots(queryClient)
  return state
}

export async function pickupDeliveryCommand(
  queryClient: QueryClient,
  orderId: number,
): Promise<DeliveryState> {
  const state = (await pickupDelivery(orderId)).data
  await refreshCourierSnapshots(queryClient)
  return state
}

export async function deliverDeliveryCommand(
  queryClient: QueryClient,
  orderId: number,
): Promise<DeliveryState> {
  const state = (await deliverDelivery(orderId)).data
  await refreshCourierSnapshots(queryClient)
  return state
}
