import { createRouter, createWebHistory } from 'vue-router'
import { session } from './store'
import AdminLoginView from './views/AdminLoginView.vue'
import AdminDashboardView from './views/AdminDashboardView.vue'
import UsersConsoleView from './views/UsersConsoleView.vue'
import SecurityConsoleView from './views/SecurityConsoleView.vue'
import AuditConsoleView from './views/AuditConsoleView.vue'
import BillingPlansView from './views/BillingPlansView.vue'
import BillingSubscriptionsView from './views/BillingSubscriptionsView.vue'
import BillingUsageView from './views/BillingUsageView.vue'
import BillingBillsView from './views/BillingBillsView.vue'
import BillingInvoicesView from './views/BillingInvoicesView.vue'
import BillingProvisioningView from './views/BillingProvisioningView.vue'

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
