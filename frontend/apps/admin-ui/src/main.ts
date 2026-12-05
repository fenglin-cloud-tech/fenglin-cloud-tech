import { createApp } from 'vue'
import { createPinia } from 'pinia'
import '@fenglin/design-tokens/tokens.css'
import '@fenglin/design-tokens/themes/float.css'
import '@fenglin/design-tokens/themes/float-compact.css'
import { permissionDirective } from '@fenglin/ui-admin'
import App from './App.vue'
import router from './router'
import { setUnauthorizedHandler } from '@fenglin/api-client'
import './styles/global.css'
import './styles/theme-float.css'

const app = createApp(App)
app.use(createPinia())
app.use(router)
app.directive('perm', permissionDirective)

setUnauthorizedHandler(() => {
  if (router.currentRoute.value.name !== 'login') {
    router.replace({ name: 'login', query: { redirect: router.currentRoute.value.fullPath } })
  }
})

app.mount('#app')
