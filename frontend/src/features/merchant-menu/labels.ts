import type { Locale } from '@/shared/i18n'

export interface MerchantMenuLabels {
  title: string
  subtitle: string
  storeLabel: string
  storePlaceholder: string
  storeLoading: string
  storeEmpty: string
  manageStores: string
  refresh: string
  storeRequiredTitle: string
  storeRequiredDescription: string
  loading: string
  loadFailedTitle: string
  loadFailedDescription: string
  signInRequiredTitle: string
  signInRequiredDescription: string
  forbiddenTitle: string
  forbiddenDescription: string
  notFoundTitle: string
  notFoundDescription: string
  signIn: string
  retry: string
  categoryCount: string
  dishCount: string
  availableCount: string
  categoriesTitle: string
  addCategory: string
  categoryName: string
  categoryNamePlaceholder: string
  parentCategory: string
  topLevelCategory: string
  sortOrder: string
  save: string
  cancel: string
  edit: string
  delete: string
  confirmDelete: string
  emptyCategoriesTitle: string
  emptyCategoriesDescription: string
  menuTitle: string
  addDish: string
  noDishes: string
  dishName: string
  dishNamePlaceholder: string
  dishDescription: string
  dishDescriptionPlaceholder: string
  price: string
  category: string
  availability: string
  available: string
  unavailable: string
  uploadImage: string
  uploadingImage: string
  imageInvalidType: string
  imageTooLarge: string
  imageUploaded: string
  categoryCreated: string
  categoryUpdated: string
  categoryDeleted: string
  dishCreated: string
  dishUpdated: string
  dishDeleted: string
  availabilityUpdated: string
  actionFailed: string
  conflict: string
  invalidInput: string
}

export const merchantMenuLabels: Record<Locale, MerchantMenuLabels> = {
  en: {
    title: 'Merchant menu',
    subtitle: 'Maintain this store categories, dishes, availability, and photos.',
    storeLabel: 'Current store',
    storePlaceholder: 'Select a store',
    storeLoading: 'Loading stores...',
    storeEmpty: 'No stores yet',
    manageStores: 'Manage stores',
    refresh: 'Refresh',
    storeRequiredTitle: 'Choose a store',
    storeRequiredDescription: 'Select or create one of your merchant stores to load its menu.',
    loading: 'Loading the store menu...',
    loadFailedTitle: 'Menu could not be loaded',
    loadFailedDescription: 'Check the store ID and service connection, then try again.',
    signInRequiredTitle: 'Session expired',
    signInRequiredDescription: 'Sign in again with your merchant account to load this store menu.',
    forbiddenTitle: 'This store is not available',
    forbiddenDescription: 'The signed-in merchant account is not authorised for this store.',
    notFoundTitle: 'Store not found',
    notFoundDescription: 'Check the store ID and try again.',
    signIn: 'Sign in',
    retry: 'Try again',
    categoryCount: 'Categories',
    dishCount: 'Dishes',
    availableCount: 'Available',
    categoriesTitle: 'Categories',
    addCategory: 'Add category',
    categoryName: 'Category name',
    categoryNamePlaceholder: 'Rice bowls, drinks...',
    parentCategory: 'Parent category',
    topLevelCategory: 'Top level',
    sortOrder: 'Sort order',
    save: 'Save',
    cancel: 'Cancel',
    edit: 'Edit',
    delete: 'Delete',
    confirmDelete: 'Confirm delete',
    emptyCategoriesTitle: 'No categories yet',
    emptyCategoriesDescription: 'Add the first category before creating dishes.',
    menuTitle: 'Dishes',
    addDish: 'Add dish',
    noDishes: 'No dishes in this category',
    dishName: 'Dish name',
    dishNamePlaceholder: 'Herbal roast chicken',
    dishDescription: 'Description',
    dishDescriptionPlaceholder: 'Ingredients, preparation, or serving notes',
    price: 'Price',
    category: 'Category',
    availability: 'Availability',
    available: 'Available',
    unavailable: 'Unavailable',
    uploadImage: 'Upload dish image',
    uploadingImage: 'Uploading image',
    imageInvalidType: 'Choose a JPEG, PNG, or WebP image.',
    imageTooLarge: 'Choose an image no larger than 5 MB.',
    imageUploaded: 'Dish image updated.',
    categoryCreated: 'Category created.',
    categoryUpdated: 'Category updated.',
    categoryDeleted: 'Category deleted.',
    dishCreated: 'Dish created.',
    dishUpdated: 'Dish updated.',
    dishDeleted: 'Dish deleted.',
    availabilityUpdated: 'Dish availability updated.',
    actionFailed: 'The menu could not be updated. Try again.',
    conflict: 'This change conflicts with the current menu. Refresh and try again.',
    invalidInput: 'Complete the required menu fields with valid values.',
  },
  zh: {
    title: '商家菜单管理',
    subtitle: '维护当前门店的分类、菜品、上下架状态和图片。',
    storeLabel: '当前门店',
    storePlaceholder: '选择门店',
    storeLoading: '正在加载门店...',
    storeEmpty: '暂无门店',
    manageStores: '管理门店',
    refresh: '刷新',
    storeRequiredTitle: '选择门店',
    storeRequiredDescription: '选择或新建当前商家账号下的门店，以加载该门店的菜单。',
    loading: '正在加载门店菜单...',
    loadFailedTitle: '菜单加载失败',
    loadFailedDescription: '请检查门店 ID 和服务连接后重试。',
    signInRequiredTitle: '登录状态已失效',
    signInRequiredDescription: '请重新登录商家账号后加载该门店菜单。',
    forbiddenTitle: '无法访问该门店',
    forbiddenDescription: '当前商家账号没有该门店的管理授权。',
    notFoundTitle: '门店不存在',
    notFoundDescription: '请检查门店 ID 后重试。',
    signIn: '去登录',
    retry: '重试',
    categoryCount: '分类',
    dishCount: '菜品',
    availableCount: '在售',
    categoriesTitle: '分类',
    addCategory: '新增分类',
    categoryName: '分类名称',
    categoryNamePlaceholder: '盖饭、饮品...',
    parentCategory: '父分类',
    topLevelCategory: '一级分类',
    sortOrder: '排序',
    save: '保存',
    cancel: '取消',
    edit: '编辑',
    delete: '删除',
    confirmDelete: '确认删除',
    emptyCategoriesTitle: '还没有分类',
    emptyCategoriesDescription: '新增第一个分类后再创建菜品。',
    menuTitle: '菜品',
    addDish: '新增菜品',
    noDishes: '该分类下还没有菜品',
    dishName: '菜品名称',
    dishNamePlaceholder: '香草烤鸡饭',
    dishDescription: '描述',
    dishDescriptionPlaceholder: '食材、做法或份量说明',
    price: '价格',
    category: '分类',
    availability: '售卖状态',
    available: '在售',
    unavailable: '已下架',
    uploadImage: '上传菜品图片',
    uploadingImage: '正在上传图片',
    imageInvalidType: '请选择 JPEG、PNG 或 WebP 图片。',
    imageTooLarge: '请选择不超过 5 MB 的图片。',
    imageUploaded: '菜品图片已更新。',
    categoryCreated: '分类已创建。',
    categoryUpdated: '分类已更新。',
    categoryDeleted: '分类已删除。',
    dishCreated: '菜品已创建。',
    dishUpdated: '菜品已更新。',
    dishDeleted: '菜品已删除。',
    availabilityUpdated: '菜品售卖状态已更新。',
    actionFailed: '菜单更新失败，请重试。',
    conflict: '该操作与当前菜单冲突，请刷新后重试。',
    invalidInput: '请完整填写有效的菜单字段。',
  },
}
