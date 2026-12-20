import { createRouter, createWebHistory } from 'vue-router'
import { session } from './store'
import AdminLoginView from './views/AdminLoginView.vue'
import AdminDashboardView from './views/AdminDashboardView.vue'
import UsersConsoleView from './views/UsersConsoleView.vue'
import SecurityConsoleView from './views/SecurityConsoleView.vue'
import AuditConsoleView from './views/AuditConsoleView.vue'
import SuiteCatalogView from './views/SuiteCatalogView.vue'
import SuiteProvisioningView from './views/SuiteProvisioningView.vue'
import TenantSuitesView from './views/TenantSuitesView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/dashboard' },
    { path: '/login', name: 'login', component: AdminLoginView, meta: { public: true } },
    { path: '/dashboard', name: 'dashboard', component: AdminDashboardView },
    // 三员分离的控制台入口：三个路由各自对应独立角色，服务端再做权限点校验
    { path: '/console/users', name: 'console-users', component: UsersConsoleView },
    { path: '/console/security', name: 'console-security', component: SecurityConsoleView },
    { path: '/console/audit', name: 'console-audit', component: AuditConsoleView },
    // 行业套件：目录、租户开通向导、租户套件管理（服务端按 admin.suite.* 权限点校验）
    { path: '/suites', name: 'suite-catalog', component: SuiteCatalogView },
    { path: '/tenants/provision', name: 'suite-provisioning', component: SuiteProvisioningView },
    { path: '/tenant-suites', name: 'tenant-suites', component: TenantSuitesView }
  ]
})

router.beforeEach(to => {
  if (to.meta.public) {
    return session.token ? { name: 'dashboard' } : true
  }
  return session.token ? true : { name: 'login' }
})
