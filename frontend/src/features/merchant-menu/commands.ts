import type {
  MenuCategoryCreateRequest,
  MenuItemCreateRequest,
  StoreMenu,
} from '@/shared/api/generated/models'
import { MediaPurpose } from '@/shared/api/generated/models/mediaPurpose'
import { uploadFile } from '@/shared/api/generated/endpoints/media/media'
import {
  createMerchantMenuCategory,
  createMerchantMenuItem,
  deleteMerchantMenuCategory,
  deleteMerchantMenuItem,
  updateMerchantMenuCategory,
  updateMerchantMenuItem,
} from '@/shared/api/generated/endpoints/merchant-menu/merchant-menu'
import type { QueryClient } from '@tanstack/vue-query'
import { merchantMenuKeys } from './queries'

function storeMenuSnapshot(queryClient: QueryClient, storeId: number, menu: StoreMenu): StoreMenu {
  queryClient.setQueryData(merchantMenuKeys.store(storeId), menu)
  return menu
}

export async function saveMenuCategoryCommand(
  queryClient: QueryClient,
  storeId: number,
  categoryId: number | null,
  request: MenuCategoryCreateRequest,
): Promise<StoreMenu> {
  const menu =
    categoryId === null
      ? (await createMerchantMenuCategory(storeId, request)).data
      : (await updateMerchantMenuCategory(storeId, categoryId, request)).data
  return storeMenuSnapshot(queryClient, storeId, menu)
}

export async function deleteMenuCategoryCommand(
  queryClient: QueryClient,
  storeId: number,
  categoryId: number,
): Promise<StoreMenu> {
  return storeMenuSnapshot(
    queryClient,
    storeId,
    (await deleteMerchantMenuCategory(storeId, categoryId)).data,
  )
}

export async function saveMenuItemCommand(
  queryClient: QueryClient,
  storeId: number,
  itemId: number | null,
  request: MenuItemCreateRequest,
): Promise<StoreMenu> {
  const menu =
    itemId === null
      ? (await createMerchantMenuItem(storeId, request)).data
      : (await updateMerchantMenuItem(storeId, itemId, request)).data
  return storeMenuSnapshot(queryClient, storeId, menu)
}

export async function deleteMenuItemCommand(
  queryClient: QueryClient,
  storeId: number,
  itemId: number,
): Promise<StoreMenu> {
  return storeMenuSnapshot(
    queryClient,
    storeId,
    (await deleteMerchantMenuItem(storeId, itemId)).data,
  )
}

export async function setMenuItemAvailabilityCommand(
  queryClient: QueryClient,
  storeId: number,
  itemId: number,
  isAvailable: boolean,
): Promise<StoreMenu> {
  return storeMenuSnapshot(
    queryClient,
    storeId,
    (await updateMerchantMenuItem(storeId, itemId, { isAvailable })).data,
  )
}

export async function uploadMenuItemImageCommand(
  queryClient: QueryClient,
  storeId: number,
  itemId: number,
  file: File,
): Promise<StoreMenu> {
  const uploaded = (
    await uploadFile(
      { file },
      {
        purpose: MediaPurpose.MENU_ITEM,
        storeId,
      },
    )
  ).data
  return storeMenuSnapshot(
    queryClient,
    storeId,
    (await updateMerchantMenuItem(storeId, itemId, { imageUrl: uploaded.path })).data,
  )
}
