import type { Locale } from '@/shared/i18n'

export interface TrackingLabels {
  title: string
  order: string
  subtitle: string
  live: string
  connecting: string
  reconnecting: string
  closed: string
  loading: string
  invalidOrder: string
  invalidOrderDescription: string
  loadFailedTitle: string
  loadFailedDescription: string
  forbiddenTitle: string
  forbiddenDescription: string
  signIn: string
  retry: string
  progress: string
  mapTitle: string
  storeLocation: string
  deliveryLocation: string
  mapFallback: string
  mapApproximate: string
  courierRoutePosition: string
  assignedAt: string
  pickedUpAt: string
  deliveredAt: string
  reviewTitle: string
  reviewUnavailable: string
  reviewSubmitted: string
  reviewSubmittedDescription: string
}

export const trackingLabels: Record<Locale, TrackingLabels> = {
  en: {
    title: 'Order tracking',
    order: 'Order',
    subtitle: 'Follow preparation, pickup, delivery and the route to your address.',
    live: 'Tracking live',
    connecting: 'Connecting tracking',
    reconnecting: 'Reconnecting tracking',
    closed: 'Tracking disconnected',
    loading: 'Loading the latest order snapshot...',
    invalidOrder: 'Invalid order ID',
    invalidOrderDescription: 'Open this page with a positive numeric order ID.',
    loadFailedTitle: 'Tracking could not be loaded',
    loadFailedDescription: 'Check the order ID and service connection, then try again.',
    forbiddenTitle: 'Order access required',
    forbiddenDescription: 'Sign in as the customer who owns this order to view tracking.',
    signIn: 'Sign in',
    retry: 'Try again',
    progress: 'Fulfillment progress',
    mapTitle: 'Pickup and delivery route',
    storeLocation: 'Pickup location',
    deliveryLocation: 'Delivery address',
    mapFallback: 'Map coordinates are unavailable. The route summary remains available.',
    mapApproximate: 'Courier marker is an estimate between pickup and delivery.',
    courierRoutePosition: 'Courier position estimate',
    assignedAt: 'Courier assigned',
    pickedUpAt: 'Picked up',
    deliveredAt: 'Delivered',
    reviewTitle: 'Order review',
    reviewUnavailable: 'Review becomes available after the order is delivered.',
    reviewSubmitted: 'Review submitted',
    reviewSubmittedDescription: 'Thanks. This order already has a submitted review.',
  },
  zh: {
    title: '订单追踪',
    order: '订单',
    subtitle: '查看备餐、取餐、配送进度，以及通往收货地址的路线。',
    live: '追踪实时连接',
    connecting: '正在连接追踪',
    reconnecting: '追踪重连中',
    closed: '追踪连接已断开',
    loading: '正在加载最新订单快照...',
    invalidOrder: '订单 ID 无效',
    invalidOrderDescription: '请使用大于 0 的数字订单 ID 打开此页面。',
    loadFailedTitle: '无法加载订单追踪',
    loadFailedDescription: '请检查订单 ID 与服务连接后重试。',
    forbiddenTitle: '需要顾客订单权限',
    forbiddenDescription: '请使用该订单所属顾客账号登录后查看追踪。',
    signIn: '去登录',
    retry: '重试',
    progress: '履约进度',
    mapTitle: '取餐与配送路线',
    storeLocation: '取餐位置',
    deliveryLocation: '收货地址',
    mapFallback: '地图坐标暂不可用，仍可查看路线摘要。',
    mapApproximate: '骑手标记为取餐点与收货点之间的估算位置。',
    courierRoutePosition: '骑手估算位置',
    assignedAt: '骑手已接单',
    pickedUpAt: '已取餐',
    deliveredAt: '已送达',
    reviewTitle: '订单评价',
    reviewUnavailable: '订单送达后可以提交评价。',
    reviewSubmitted: '评价已提交',
    reviewSubmittedDescription: '感谢反馈，该订单已经提交过评价。',
  },
}
