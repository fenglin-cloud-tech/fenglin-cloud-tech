// 丰麟云枢 · 侧栏折叠状态：全局单例 + 本地持久化，供各微应用共用。
// 仅承载「展示态」，不参与路由与权限判断。
import { reactive } from 'vue'

const STORAGE_KEY = 'fl.ui.sidebar.collapsed'

function readCollapsed() {
  if (typeof window === 'undefined') {
    return false
  }
  try {
    return window.localStorage.getItem(STORAGE_KEY) === '1'
  } catch {
    return false
  }
}

export const sidebar = reactive({
  collapsed: readCollapsed(),
  // 平板/移动端抽屉展开态（桌面端不使用）
  open: false
})

function persist() {
  try {
    window.localStorage.setItem(STORAGE_KEY, sidebar.collapsed ? '1' : '0')
  } catch {
    // 隐私模式下忽略写入失败
  }
}

export function toggleSidebar() {
  sidebar.collapsed = !sidebar.collapsed
  persist()
}

export function collapseSidebar() {
  sidebar.collapsed = true
  persist()
}

export function expandSidebar() {
  sidebar.collapsed = false
  persist()
}

export function openSidebar() {
  sidebar.open = true
}

export function closeSidebar() {
  sidebar.open = false
}

export function useSidebar() {
  return { sidebar, toggleSidebar, collapseSidebar, expandSidebar, openSidebar, closeSidebar }
}
