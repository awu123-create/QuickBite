export type Locale = 'en' | 'zh'

export interface MessageTexts {
  skipToContent: string
  workspace: string
  navigation: string
  home: string
  customerOrders: string
  profile: string
  merchantOrders: string
  merchantMenu: string
  merchantStores: string
  merchantAnalytics: string
  courierWorkspace: string
  signIn: string
  signOut: string
  signedInAs: string
  language: string
  foundation: string
  title: string
  subtitle: string
  backend: string
  backendValue: string
  frontend: string
  frontendValue: string
  database: string
  databaseValue: string
  configured: string
  runtimeTitle: string
  runtimeHint: string
  checking: string
  online: string
  offline: string
  recheck: string
  lastChecked: string
}

export type MessageDictionary = Record<Locale, MessageTexts>

export const messages: MessageDictionary = {
  en: {
    skipToContent: 'Skip to main content',
    workspace: 'Operations',
    navigation: 'Primary navigation',
    home: 'Home',
    customerOrders: 'My orders',
    profile: 'Profile',
    merchantOrders: 'Merchant orders',
    merchantMenu: 'Merchant menu',
    merchantStores: 'Merchant stores',
    merchantAnalytics: 'Analytics',
    courierWorkspace: 'Courier',
    signIn: 'Sign in',
    signOut: 'Sign out',
    signedInAs: 'Signed in as',
    language: 'Interface language',
    foundation: 'Platform foundation',
    title: 'QuickBite',
    subtitle: 'A working shell for the ordering and delivery platform.',
    backend: 'Backend API',
    backendValue: 'Spring Boot 3.5 / Java 21',
    frontend: 'Web client',
    frontendValue: 'Vue 3.5 / Vite 8 / Tailwind CSS 4',
    database: 'Database',
    databaseValue: 'MySQL 8.4',
    configured: 'Configured',
    runtimeTitle: 'Runtime check',
    runtimeHint: 'Verifies that this page can reach the API and its MySQL database.',
    checking: 'Checking services',
    online: 'API and database reachable',
    offline: 'Service check failed',
    recheck: 'Recheck',
    lastChecked: 'Last checked',
  },
  zh: {
    skipToContent: '跳到主要内容',
    workspace: '运营工作台',
    navigation: '主导航',
    home: '首页',
    customerOrders: '我的订单',
    profile: '个人资料',
    merchantOrders: '商家订单',
    merchantMenu: '商家菜单',
    merchantStores: '商家门店',
    merchantAnalytics: '经营看板',
    courierWorkspace: '骑手工作台',
    signIn: '登录',
    signOut: '退出登录',
    signedInAs: '当前用户',
    language: '界面语言',
    foundation: '平台基础骨架',
    title: 'QuickBite',
    subtitle: '外卖点餐与配送平台的可运行项目骨架。',
    backend: '后端 API',
    backendValue: 'Spring Boot 3.5 / Java 21',
    frontend: 'Web 客户端',
    frontendValue: 'Vue 3.5 / Vite 8 / Tailwind CSS 4',
    database: '数据库',
    databaseValue: 'MySQL 8.4',
    configured: '已配置',
    runtimeTitle: '运行状态检查',
    runtimeHint: '验证当前页面能否访问 API 及其 MySQL 数据库连接。',
    checking: '正在检查服务',
    online: 'API 与数据库连接正常',
    offline: '服务检查失败',
    recheck: '重新检查',
    lastChecked: '上次检查',
  },
}
