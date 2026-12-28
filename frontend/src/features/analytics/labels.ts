import type { Locale } from '@/shared/i18n'

export interface AnalyticsLabels {
  eyebrow: string
  title: string
  subtitle: string
  storeLabel: string
  storePlaceholder: string
  storeLoading: string
  storeEmpty: string
  manageStores: string
  refresh: string
  chooseStoreTitle: string
  chooseStoreDescription: string
  loading: string
  forbiddenTitle: string
  forbiddenDescription: string
  signIn: string
  errorTitle: string
  errorDescription: string
  retry: string
  summaryTitle: string
  paidOrders: string
  revenue: string
  averageOrderValue: string
  asOfDate: string
  trendTitle: string
  trendSubtitle: string
  completedDeliveries: string
  averageDeliveryMinutes: string
  minutesUnit: string
  customerSalesTitle: string
  itemRevenueTitle: string
  unsoldTitle: string
  categoryHierarchyTitle: string
  storeAverageTitle: string
  categoryPremiumTitle: string
  audiencesTitle: string
  reachTitle: string
  reviewedTitle: string
  awaitingReviewTitle: string
  fullCoverageTitle: string
  fulfillmentTitle: string
  customer: string
  orders: string
  amount: string
  item: string
  category: string
  unitsSold: string
  price: string
  parentCategory: string
  orderId: string
  status: string
  paymentMethod: string
  courier: string
  rating: string
  topLevel: string
  customers: string
  peopleUnit: string
  noRows: string
  nullValue: string
}

export const analyticsLabels: Record<Locale, AnalyticsLabels> = {
  en: {
    eyebrow: 'Merchant insights',
    title: 'Store analytics',
    subtitle: 'Business metrics scoped to one authorized store, refreshed from live database data.',
    storeLabel: 'Store',
    storePlaceholder: 'Select a managed store',
    storeLoading: 'Loading your stores…',
    storeEmpty: 'No managed stores yet',
    manageStores: 'Manage stores',
    refresh: 'Refresh',
    chooseStoreTitle: 'Select a store',
    chooseStoreDescription: 'Enter one of your store IDs above to load its operating metrics.',
    loading: 'Loading store analytics…',
    forbiddenTitle: 'Store access unavailable',
    forbiddenDescription: 'Sign in with an authorized merchant account for this store.',
    signIn: 'Sign in',
    errorTitle: 'Could not load analytics',
    errorDescription: 'The analytics request failed. Check the connection and try again.',
    retry: 'Retry',
    summaryTitle: 'Paid order overview',
    paidOrders: 'Paid orders',
    revenue: 'Paid revenue',
    averageOrderValue: 'Average order value',
    asOfDate: 'As of',
    trendTitle: 'Last 30 days paid order trend',
    trendSubtitle: 'Daily paid order volume and delivery efficiency by payment date.',
    completedDeliveries: 'Completed deliveries',
    averageDeliveryMinutes: 'Avg. delivery time',
    minutesUnit: 'min',
    customerSalesTitle: 'Top spending customers',
    itemRevenueTitle: 'Best-selling dishes by revenue',
    unsoldTitle: 'Menu items without paid sales',
    categoryHierarchyTitle: 'Category structure',
    storeAverageTitle: 'Priced above store average',
    categoryPremiumTitle: 'Priced above category average',
    audiencesTitle: 'Customer segments',
    reachTitle: 'Total active customers',
    reviewedTitle: 'Customers who reviewed',
    awaitingReviewTitle: 'Awaiting review invite',
    fullCoverageTitle: 'All-category regulars',
    fulfillmentTitle: 'Recent order fulfillment',
    customer: 'Customer',
    orders: 'Orders',
    amount: 'Amount',
    item: 'Dish',
    category: 'Category',
    unitsSold: 'Units sold',
    price: 'Price',
    parentCategory: 'Parent category',
    orderId: 'Order',
    status: 'Status',
    paymentMethod: 'Payment',
    courier: 'Courier',
    rating: 'Rating',
    topLevel: 'Top level',
    customers: 'Customers',
    peopleUnit: 'people',
    noRows: 'No matching records.',
    nullValue: '—',
  },
  zh: {
    eyebrow: '经营分析',
    title: '门店经营看板',
    subtitle: '按单店授权的实时数据库经营指标，覆盖门店销售、菜品定价与客群分析。',
    storeLabel: '门店',
    storePlaceholder: '选择管理的门店',
    storeLoading: '正在加载你的门店…',
    storeEmpty: '暂无可管理的门店',
    manageStores: '管理门店',
    refresh: '刷新数据',
    chooseStoreTitle: '请选择门店',
    chooseStoreDescription: '在上方输入你有权限管理的门店 ID 后加载经营指标。',
    loading: '正在加载门店经营数据…',
    forbiddenTitle: '无法访问该门店',
    forbiddenDescription: '请使用拥有该门店授权的商家账号登录。',
    signIn: '去登录',
    errorTitle: '经营数据加载失败',
    errorDescription: '请求经营数据时出错，请检查网络连接后重试。',
    retry: '重试',
    summaryTitle: '已付款订单概览',
    paidOrders: '已付款订单',
    revenue: '已付款营收',
    averageOrderValue: '平均客单价',
    asOfDate: '统计日期',
    trendTitle: '近 30 天已付款单量趋势',
    trendSubtitle: '按付款日期统计每日单量，并汇总同期配送效率。',
    completedDeliveries: '已完成配送',
    averageDeliveryMinutes: '平均配送时长',
    minutesUnit: '分钟',
    customerSalesTitle: '高消费顾客排行',
    itemRevenueTitle: '菜品营收排行',
    unsoldTitle: '暂无有效销量的菜品',
    categoryHierarchyTitle: '菜单分类结构',
    storeAverageTitle: '高于全店均价的菜品',
    categoryPremiumTitle: '高于分类均价的菜品',
    audiencesTitle: '客群结构分析',
    reachTitle: '活跃顾客总数',
    reviewedTitle: '已评价顾客',
    awaitingReviewTitle: '待邀评顾客',
    fullCoverageTitle: '全品类常客',
    fulfillmentTitle: '近期订单履约',
    customer: '顾客',
    orders: '订单数',
    amount: '金额',
    item: '菜品',
    category: '分类',
    unitsSold: '销量',
    price: '售价',
    parentCategory: '父分类',
    orderId: '订单号',
    status: '状态',
    paymentMethod: '支付方式',
    courier: '骑手',
    rating: '评分',
    topLevel: '一级分类',
    customers: '顾客名单',
    peopleUnit: '人',
    noRows: '暂无匹配记录。',
    nullValue: '—',
  },
}
