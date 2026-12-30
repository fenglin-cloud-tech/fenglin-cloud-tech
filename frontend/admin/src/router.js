import { createRouter, createWebHistory } from 'vue-router'
import { createScrollBehavior } from '../../shared/design/scroll.js'
import { session } from './store'
import AdminLoginView from './views/AdminLoginView.vue'
import AdminDashboardView from './views/AdminDashboardView.vue'
import UsersConsoleView from './views/UsersConsoleView.vue'
import SecurityConsoleView from './views/SecurityConsoleView.vue'
import AuditConsoleView from './views/AuditConsoleView.vue'
import SuiteCatalogView from './views/SuiteCatalogView.vue'
import SuiteProvisioningView from './views/SuiteProvisioningView.vue'
import TenantSuitesView from './views/TenantSuitesView.vue'
import TenantMembersView from './views/TenantMembersView.vue'
import SuiteFactoryView from './views/SuiteFactoryView.vue'
import ConnectorConsoleView from './views/ConnectorConsoleView.vue'
import BillingPlansView from './views/BillingPlansView.vue'
import BillingSubscriptionsView from './views/BillingSubscriptionsView.vue'
import BillingUsageView from './views/BillingUsageView.vue'
import BillingBillsView from './views/BillingBillsView.vue'
import BillingInvoicesView from './views/BillingInvoicesView.vue'
import BillingProvisioningView from './views/BillingProvisioningView.vue'

export const router = createRouter({
  history: createWebHistory(),
  // 返回栈：浏览器前进/后退恢复原滚动位置，新页面回到顶部
  scrollBehavior: createScrollBehavior(),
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
    { path: '/tenant-suites', name: 'tenant-suites', component: TenantSuitesView },
    // 租户成员与角色授权（IAM /api/admin/console/tenants/{tenantId}/members）
    { path: '/tenants/members', name: 'tenant-members', component: TenantMembersView },
    // 生态控制台：套件工厂（制品/评审/市场）与连接器控制台（P7 后端）
    { path: '/ecosystem/suite-factory', name: 'suite-factory', component: SuiteFactoryView },
    { path: '/ecosystem/connectors', name: 'connector-console', component: ConnectorConsoleView },
    // 订阅计费控制台：管理端独立部署，接口经 8090 网关 /api/admin/billing/**
    { path: '/billing', redirect: '/billing/plans' },
    { path: '/billing/plans', name: 'billing-plans', component: BillingPlansView },
    { path: '/billing/subscriptions', name: 'billing-subscriptions', component: BillingSubscriptionsView },
    { path: '/billing/usage', name: 'billing-usage', component: BillingUsageView },
    { path: '/billing/bills', name: 'billing-bills', component: BillingBillsView },
    { path: '/billing/invoices', name: 'billing-invoices', component: BillingInvoicesView },
    { path: '/billing/provisioning', name: 'billing-provisioning', component: BillingProvisioningView }
  ]
})

router.beforeEach(to => {
  if (to.meta.public) {
    return session.token ? { name: 'dashboard' } : true
  }
  return session.token ? true : { name: 'login' }
})
