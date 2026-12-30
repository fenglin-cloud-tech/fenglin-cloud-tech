import { createRouter, createWebHistory } from 'vue-router'
import { createScrollBehavior } from '../../shared/design/scroll.js'
import { session, hasPermission, logout } from './store'
import { onAuthError } from './api'
import { workbench, refreshEntitlements } from './workbench-store'
import { unitCodesForEntry, entitlementUnits } from './suite/derive'
import LoginView from './views/LoginView.vue'
import ActivateView from './views/ActivateView.vue'
import TenantSelectView from './views/TenantSelectView.vue'
import WorkbenchView from './views/WorkbenchView.vue'
import SearchView from './views/SearchView.vue'
import TodoCenterView from './views/TodoCenterView.vue'
import MessageCenterView from './views/MessageCenterView.vue'
import AppCenterView from './views/AppCenterView.vue'
import ExpenseAppView from './views/ExpenseAppView.vue'
import HcmAppView from './views/HcmAppView.vue'
import FinAppView from './views/FinAppView.vue'
import EamAppView from './views/EamAppView.vue'
import GrcAppView from './views/GrcAppView.vue'
import PayAppView from './views/PayAppView.vue'
import OacAppView from './views/OacAppView.vue'
import ScmAppView from './views/ScmAppView.vue'
import CrmAppView from './views/CrmAppView.vue'
import PmAppView from './views/PmAppView.vue'
import BiAppView from './views/BiAppView.vue'
import AiAppView from './views/AiAppView.vue'
import MomAppView from './views/MomAppView.vue'
import EduAppView from './views/EduAppView.vue'
import TmsAppView from './views/TmsAppView.vue'
import ClnAppView from './views/ClnAppView.vue'
import PosAppView from './views/PosAppView.vue'
import BillingSelfView from './views/BillingSelfView.vue'
import NotFoundView from './views/NotFoundView.vue'

const routes = [
  { path: '/', redirect: '/workbench' },
  { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
  { path: '/activate', name: 'activate', component: ActivateView, meta: { public: true } },
  { path: '/tenants', name: 'tenants', component: TenantSelectView },
  { path: '/workbench', name: 'workbench', component: WorkbenchView, meta: { requiresTenant: true } },
  { path: '/workbench/search', name: 'search', component: SearchView, meta: { requiresTenant: true } },
  { path: '/workbench/todos', name: 'todos', component: TodoCenterView, meta: { requiresTenant: true } },
  { path: '/workbench/messages', name: 'messages', component: MessageCenterView, meta: { requiresTenant: true } },
  { path: '/workbench/apps', name: 'apps', component: AppCenterView, meta: { requiresTenant: true } },
  { path: '/workbench/billing', name: 'billing', component: BillingSelfView, meta: { requiresTenant: true } },
  { path: '/apps/expense', name: 'expense', component: ExpenseAppView, meta: { requiresTenant: true } },
  { path: '/apps/hcm', name: 'hcm', component: HcmAppView, meta: { requiresTenant: true } },
  { path: '/apps/fin', name: 'fin', component: FinAppView, meta: { requiresTenant: true } },
  { path: '/apps/eam', name: 'eam', component: EamAppView, meta: { requiresTenant: true } },
  { path: '/apps/grc', name: 'grc', component: GrcAppView, meta: { requiresTenant: true } },
  { path: '/apps/pay', name: 'pay', component: PayAppView, meta: { requiresTenant: true } },
  { path: '/apps/oac', name: 'oac', component: OacAppView, meta: { requiresTenant: true } },
  { path: '/apps/scm', name: 'scm', component: ScmAppView, meta: { requiresTenant: true } },
  { path: '/apps/crm', name: 'crm', component: CrmAppView, meta: { requiresTenant: true } },
  { path: '/apps/pm', name: 'pm', component: PmAppView, meta: { requiresTenant: true } },
  { path: '/apps/bi', name: 'bi', component: BiAppView, meta: { requiresTenant: true } },
  { path: '/apps/ai', name: 'ai', component: AiAppView, meta: { requiresTenant: true } },
  { path: '/apps/mom', name: 'mom', component: MomAppView, meta: { requiresTenant: true } },
  { path: '/apps/edu', name: 'edu', component: EduAppView, meta: { requiresTenant: true } },
  { path: '/apps/tms', name: 'tms', component: TmsAppView, meta: { requiresTenant: true } },
  { path: '/apps/cln', name: 'cln', component: ClnAppView, meta: { requiresTenant: true } },
  { path: '/apps/pos', name: 'pos', component: PosAppView, meta: { requiresTenant: true } },
  // 死链兜底：未匹配路径展示 404 与返回入口，避免空白页
  { path: '/:pathMatch(.*)*', name: 'not-found', component: NotFoundView }
]

export const router = createRouter({
  history: createWebHistory(),
  // 返回栈：浏览器前进/后退恢复原滚动位置，新页面回到顶部，仅 ?tab= 变化时保持不动
  scrollBehavior: createScrollBehavior(),
  routes
})

// 401/令牌版本失效：清空本地会话（含权限与租户），页面立即收起操作入口并回到登录页
onAuthError(() => {
  const redirect = router.currentRoute.value?.fullPath
  logout()
  if (router.currentRoute.value?.name !== 'login') {
    router.push({
      name: 'login',
      query: redirect && redirect !== '/login' && redirect !== '/workbench'
        ? { redirect } : {}
    })
  }
})

router.beforeEach(async to => {
  if (to.meta.public) {
    return session.token && to.name === 'login' ? { name: 'workbench' } : true
  }
  if (!session.token) {
    // 未登录深链：携带原目标，登录并选租户后回跳
    const redirect = to.name === 'not-found' || to.fullPath === '/workbench' ? '' : to.fullPath
    return { name: 'login', query: redirect ? { redirect } : {} }
  }
  if (to.meta.requiresTenant && !session.tenantId) {
    // 已登录但未选租户：记住目标页，选租户后继续跳转（G2 无租户深链）
    if (to.fullPath !== '/workbench') {
      sessionStorage.setItem('fl.redirect', to.fullPath)
    }
    return { name: 'tenants' }
  }
  // 页面级权限：无计费读权限的角色不展示订阅与用量页
  if (to.name === 'billing' && !hasPermission('billing:read')) {
    return { name: 'workbench' }
  }
  // 深链/直达同样受权益约束：单元未安装时回到应用中心并给出提示，不装载可操作界面
  if (to.path.startsWith('/apps/')) {
    if (!workbench.entitlements) {
      await refreshEntitlements()
    }
    const units = entitlementUnits(workbench.entitlements)
    if (Array.isArray(units)) {
      const codes = unitCodesForEntry(to.path, to.query.tab)
      if (codes.length && !codes.some(code => units.includes(code))) {
        return { name: 'apps', query: { blocked: to.fullPath } }
      }
    }
  }
  return true
})
