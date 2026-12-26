import App from '@/app/App.vue'
import { createAppQueryClient } from '@/app/query-client'
import { createAppRouter } from '@/app/router'
import '@/style.css'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { createApp } from 'vue'

const router = createAppRouter()

createApp(App)
  .use(VueQueryPlugin, { queryClient: createAppQueryClient() })
  .use(router)
  .mount('#app')
