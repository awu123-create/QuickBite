import type {
  FileUpload,
  MenuCategoryCreateRequest,
  MenuCategoryUpdateRequest,
  MenuItemCreateRequest,
  MenuItemUpdateRequest,
  StoreMenu,
} from '@/shared/api/generated/models'
import { MediaPurpose } from '@/shared/api/generated/models/mediaPurpose'
import {
  createMerchantMenuCategory,
  createMerchantMenuItem,
  deleteMerchantMenuCategory,
  deleteMerchantMenuItem,
  getMerchantMenu,
  updateMerchantMenuCategory,
  updateMerchantMenuItem,
} from '@/shared/api/generated/endpoints/merchant-menu/merchant-menu'
import { uploadFile } from '@/shared/api/generated/endpoints/media/media'

export async function fetchMerchantMenu(storeId: number, signal?: AbortSignal): Promise<StoreMenu> {
  const response = await getMerchantMenu(storeId, { signal })
  return response.data
}

export async function createMenuCategory(
  storeId: number,
  request: MenuCategoryCreateRequest,
): Promise<StoreMenu> {
  const response = await createMerchantMenuCategory(storeId, request)
  return response.data
}

export async function updateMenuCategory(
  storeId: number,
  categoryId: number,
  request: MenuCategoryUpdateRequest,
): Promise<StoreMenu> {
  const response = await updateMerchantMenuCategory(storeId, categoryId, request)
  return response.data
}

export async function removeMenuCategory(storeId: number, categoryId: number): Promise<StoreMenu> {
  const response = await deleteMerchantMenuCategory(storeId, categoryId)
  return response.data
}

export async function createMenuItem(
  storeId: number,
  request: MenuItemCreateRequest,
): Promise<StoreMenu> {
  const response = await createMerchantMenuItem(storeId, request)
  return response.data
}

export async function updateMenuItem(
  storeId: number,
  itemId: number,
  request: MenuItemUpdateRequest,
): Promise<StoreMenu> {
  const response = await updateMerchantMenuItem(storeId, itemId, request)
  return response.data
}

export async function removeMenuItem(storeId: number, itemId: number): Promise<StoreMenu> {
  const response = await deleteMerchantMenuItem(storeId, itemId)
  return response.data
}

export async function uploadMenuItemImage(storeId: number, file: File): Promise<FileUpload> {
  const response = await uploadFile(
    { file },
    {
      purpose: MediaPurpose.MENU_ITEM,
      storeId,
    },
  )
  return response.data
}
