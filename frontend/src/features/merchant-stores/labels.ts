import type { Locale } from '@/shared/i18n'

export interface MerchantStoreLabels {
  title: string
  subtitle: string
  loading: string
  loadFailedTitle: string
  loadFailedDescription: string
  signInRequiredTitle: string
  signInRequiredDescription: string
  forbiddenTitle: string
  forbiddenDescription: string
  signIn: string
  retry: string
  listTitle: string
  listDescription: string
  openOrders: string
  openMenu: string
  statusOpen: string
  statusClosed: string
  createTitle: string
  createDescription: string
  name: string
  namePlaceholder: string
  city: string
  address: string
  phone: string
  openingHours: string
  cuisineType: string
  description: string
  optional: string
  create: string
  creating: string
  invalidInput: string
  created: string
  createFailed: string
}

export const merchantStoreLabels: Record<Locale, MerchantStoreLabels> = {
  en: {
    title: 'Merchant stores',
    subtitle: 'Manage every branch owned by the signed-in merchant account.',
    loading: 'Loading merchant stores...',
    loadFailedTitle: 'Stores could not be loaded',
    loadFailedDescription: 'Check the service connection and try again.',
    signInRequiredTitle: 'Session expired',
    signInRequiredDescription: 'Sign in again with your merchant account to manage its stores.',
    forbiddenTitle: 'Merchant access is required',
    forbiddenDescription: 'Sign in with a merchant account to manage its stores.',
    signIn: 'Sign in',
    retry: 'Try again',
    listTitle: 'Your stores',
    listDescription: 'Orders and menus are isolated by store.',
    openOrders: 'Open orders',
    openMenu: 'Open menu',
    statusOpen: 'Open',
    statusClosed: 'Closed',
    createTitle: 'Add another store',
    createDescription: 'The new store is added to this merchant account immediately.',
    name: 'Store name',
    namePlaceholder: 'East Branch',
    city: 'City',
    address: 'Street address',
    phone: 'Store phone',
    openingHours: 'Opening hours',
    cuisineType: 'Cuisine type',
    description: 'Store description',
    optional: 'Optional',
    create: 'Create store',
    creating: 'Creating store...',
    invalidInput: 'Complete all required store fields.',
    created: 'Store created.',
    createFailed: 'The store could not be created. Try again.',
  },
  zh: {
    title: '商家门店',
    subtitle: '管理当前商家账号拥有的全部门店。',
    loading: '正在加载商家门店...',
    loadFailedTitle: '门店加载失败',
    loadFailedDescription: '请检查服务连接后重试。',
    signInRequiredTitle: '登录状态已失效',
    signInRequiredDescription: '请重新登录商家账号后管理门店。',
    forbiddenTitle: '需要商家账号',
    forbiddenDescription: '请使用商家账号登录后管理门店。',
    signIn: '去登录',
    retry: '重试',
    listTitle: '我的门店',
    listDescription: '订单与菜单均按门店隔离。',
    openOrders: '查看订单',
    openMenu: '管理菜单',
    statusOpen: '营业中',
    statusClosed: '已打烊',
    createTitle: '新增门店',
    createDescription: '新门店会立即归属到当前商家账号。',
    name: '门店名称',
    namePlaceholder: '东城分店',
    city: '城市',
    address: '街道地址',
    phone: '门店电话',
    openingHours: '营业时间',
    cuisineType: '菜系',
    description: '门店简介',
    optional: '可选',
    create: '创建门店',
    creating: '正在创建门店...',
    invalidInput: '请完整填写所有必填门店信息。',
    created: '门店已创建。',
    createFailed: '门店创建失败，请重试。',
  },
}
