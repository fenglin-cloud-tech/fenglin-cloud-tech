// 微应用入口：由统一工作台在 /apps/edu 动态 import 后 mount
// 令牌、租户、用户、权限、组织与当前学期由工作台透传
import { createApp } from 'vue'
import App from './App.vue'
import styles from './styles.css?inline'

const STYLE_ID = 'fl-edu-app-style'
let currentApp = null

function injectStyle() {
  if (document.getElementById(STYLE_ID)) {
    return
  }
  const style = document.createElement('style')
  style.id = STYLE_ID
  style.textContent = styles
  document.head.appendChild(style)
}

export function mount(el, props = {}) {
  injectStyle()
  const app = createApp(App, props)
  app.mount(el)
  currentApp = app
  return app
}

export function unmount() {
  if (currentApp) {
    currentApp.unmount()
    currentApp = null
  }
}
