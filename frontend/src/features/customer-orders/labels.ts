import type { Locale } from '@/shared/i18n'

export interface CustomerOrderLabels {
  eyebrow: string
  title: string
  subtitle: string
  refresh: string
  refreshing: string
  loading: string
  order: string
  total: string
  itemCount: string
  deliveryAddress: string
  placedAt: string
  paidAt: string
  openOrder: string
  payNow: string
  cancelOrder: string
  cancelling: string
  confirmCancel: string
  keepOrder: string
  actionFailed: string
  emptyTitle: string
  emptyDescription: string
  signInTitle: string
  signInDescription: string
  roleTitle: string
  roleDescription: string
  signIn: string
  loadFailedTitle: string
  loadFailedDescription: string
  retry: string
}

export const customerOrderLabels: Record<Locale, CustomerOrderLabels> = {
  en: {
    eyebrow: 'Customer orders',
    title: 'My orders',
    subtitle: 'Orders placed with this account appear here automatically.',
    refresh: 'Refresh',
    refreshing: 'Refreshing',
    loading: 'Loading your orders...',
    order: 'Order',
    total: 'Total',
    itemCount: 'Items',
    deliveryAddress: 'Delivery address',
    placedAt: 'Placed',
    paidAt: 'Paid',
    openOrder: 'Track order',
    payNow: 'Pay now',
    cancelOrder: 'Cancel order',
    cancelling: 'Cancelling',
    confirmCancel: 'Confirm cancel',
    keepOrder: 'Keep order',
    actionFailed: 'The order changed. Refresh the list and try again.',
    emptyTitle: 'No orders yet',
    emptyDescription: 'Orders placed with this account will appear here automatically.',
    signInTitle: 'Sign in to view orders',
    signInDescription: 'Use the customer account that placed the order to continue.',
    roleTitle: 'Customer account required',
    roleDescription: 'Only a signed-in customer account can view its orders.',
    signIn: 'Sign in',
    loadFailedTitle: 'Orders could not be loaded',
    loadFailedDescription: 'Check the service connection, then try again.',
    retry: 'Try again',
  },
  zh: {
    eyebrow: '顾客订单',
    title: '我的订单',
    subtitle: '使用当前账号下的订单会自动显示在这里。',
    refresh: '刷新',
    refreshing: '刷新中',
    loading: '正在加载订单...',
    order: '订单',
    total: '合计',
    itemCount: '菜品件数',
    deliveryAddress: '收货地址',
    placedAt: '下单时间',
    paidAt: '付款时间',
    openOrder: '查看追踪',
    payNow: '继续付款',
    cancelOrder: '取消订单',
    cancelling: '取消中',
    confirmCancel: '确认取消',
    keepOrder: '保留订单',
    actionFailed: '订单状态已变化，请刷新后重试。',
    emptyTitle: '暂无订单',
    emptyDescription: '当前账号下单后，订单会自动显示在这里。',
    signInTitle: '登录后查看订单',
    signInDescription: '请使用下单的顾客账号登录后继续。',
    roleTitle: '需要顾客账号',
    roleDescription: '只有已登录的顾客账号才能查看自己的订单。',
    signIn: '去登录',
    loadFailedTitle: '订单加载失败',
    loadFailedDescription: '请检查服务连接后重试。',
    retry: '重试',
  },
}
