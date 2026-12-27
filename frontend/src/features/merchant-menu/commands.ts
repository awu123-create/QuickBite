import type {
  MenuCategoryCreateRequest,
  MenuItemCreateRequest,
  StoreMenu,
} from '@/shared/api/generated/models'
import type { QueryClient } from '@tanstack/vue-query'
import {
  createMenuCategory,
  createMenuItem,
  removeMenuCategory,
  removeMenuItem,
  updateMenuCategory,
  updateMenuItem,
  uploadMenuItemImage,
} from './api'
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
      ? await createMenuCategory(storeId, request)
      : await updateMenuCategory(storeId, categoryId, request)
  return storeMenuSnapshot(queryClient, storeId, menu)
}

export async function deleteMenuCategoryCommand(
  queryClient: QueryClient,
  storeId: number,
  categoryId: number,
): Promise<StoreMenu> {
  return storeMenuSnapshot(queryClient, storeId, await removeMenuCategory(storeId, categoryId))
}

export async function saveMenuItemCommand(
  queryClient: QueryClient,
  storeId: number,
  itemId: number | null,
  request: MenuItemCreateRequest,
): Promise<StoreMenu> {
  const menu =
    itemId === null
      ? await createMenuItem(storeId, request)
      : await updateMenuItem(storeId, itemId, request)
  return storeMenuSnapshot(queryClient, storeId, menu)
}

export async function deleteMenuItemCommand(
  queryClient: QueryClient,
  storeId: number,
  itemId: number,
): Promise<StoreMenu> {
  return storeMenuSnapshot(queryClient, storeId, await removeMenuItem(storeId, itemId))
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
    await updateMenuItem(storeId, itemId, { isAvailable }),
  )
}

export async function uploadMenuItemImageCommand(
  queryClient: QueryClient,
  storeId: number,
  itemId: number,
  file: File,
): Promise<StoreMenu> {
  const uploaded = await uploadMenuItemImage(storeId, file)
  return storeMenuSnapshot(
    queryClient,
    storeId,
    await updateMenuItem(storeId, itemId, { imageUrl: uploaded.path }),
  )
}
