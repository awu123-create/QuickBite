import HealthCheckView from '@/app/HealthCheckView.vue'
import AppShell from '@/shell/AppShell.vue'
import { createRouter, createWebHistory, type Router, type RouterHistory } from 'vue-router'

export function createAppRouter(history?: RouterHistory): Router {
  return createRouter({
    history: history ?? createWebHistory(),
    routes: [
      {
        path: '/',
        component: AppShell,
        children: [{ path: '', name: 'home', component: HealthCheckView }],
      },
      { path: '/:pathMatch(.*)*', redirect: '/' },
    ],
  })
}
