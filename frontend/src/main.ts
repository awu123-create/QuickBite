import App from '@/app/App.vue'
import { createAppQueryClient } from '@/app/query-client'
import { createAppRouter } from '@/app/router'
import { initializeAppVariant } from '@/shared/platform/appVariant'
import '@/style.css'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { createApp } from 'vue'

async function bootstrap(): Promise<void> {
  await initializeAppVariant()

  const router = createAppRouter()
  createApp(App)
    .use(VueQueryPlugin, { queryClient: createAppQueryClient() })
    .use(router)
    .mount('#app')
}

void bootstrap()
