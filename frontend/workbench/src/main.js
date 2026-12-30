import { createApp } from 'vue'
import App from './App.vue'
import { router } from './router'
import { permission } from './directives/permission'
import './styles.css'

createApp(App).use(router).directive('permission', permission).mount('#app')
