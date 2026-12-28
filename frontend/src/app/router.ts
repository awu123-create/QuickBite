import AppShell from '@/shell/AppShell.vue'
import { createRouter, createWebHistory, type Router, type RouterHistory } from 'vue-router'

export function createAppRouter(history?: RouterHistory): Router {
  return createRouter({
    history: history ?? createWebHistory(),
    routes: [
      {
        path: '/',
        component: AppShell,
        children: [
          {
            path: '',
            name: 'home',
            component: () => import('@/pages/home/HomePage.vue'),
          },
          {
            path: 'login',
            name: 'login',
            component: () => import('@/pages/auth/LoginPage.vue'),
          },
          {
            path: 'profile',
            name: 'profile',
            component: () => import('@/pages/profile/ProfilePage.vue'),
          },
          {
            path: 'merchant/orders',
            name: 'merchant-orders',
            component: () => import('@/pages/merchant/MerchantOrdersPage.vue'),
          },
          {
            path: 'merchant/menu',
            name: 'merchant-menu',
            component: () => import('@/pages/merchant/MerchantMenuPage.vue'),
          },
          {
            path: 'merchant/stores',
            name: 'merchant-stores',
            component: () => import('@/pages/merchant/MerchantStoresPage.vue'),
          },
          {
            path: 'merchant/analytics',
            name: 'merchant-analytics',
            component: () => import('@/pages/analytics/AnalyticsPage.vue'),
          },
          {
            path: 'courier',
            name: 'courier',
            component: () => import('@/pages/courier/CourierPage.vue'),
          },
          {
            path: 'stores/:id',
            name: 'store-ordering',
            component: () => import('@/pages/stores/StoreOrderingPage.vue'),
          },
          {
            path: 'checkout',
            name: 'checkout',
            component: () => import('@/pages/checkout/CheckoutPage.vue'),
          },
          {
            path: 'pay/:orderId',
            name: 'payment',
            component: () => import('@/pages/payment/PaymentPage.vue'),
          },
          {
            path: 'orders',
            name: 'customer-orders',
            component: () => import('@/pages/orders/CustomerOrdersPage.vue'),
          },
          {
            path: 'orders/:id',
            name: 'order-tracking',
            component: () => import('@/pages/tracking/OrderTrackingPage.vue'),
          },
          {
            path: 'health',
            name: 'health',
            component: () => import('@/pages/health/HealthCheckPage.vue'),
          },
        ],
      },
      { path: '/:pathMatch(.*)*', redirect: '/' },
    ],
  })
}
