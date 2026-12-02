import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'
import { getAccessToken } from '@fenglin/auth'
import { useAuthStore } from '@/stores/auth'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { public: true, title: '登录' },
  },
  {
    path: '/',
    component: () => import('@/layouts/DevLayout.vue'),
    redirect: '/apps',
    children: [
      {
        path: 'apps',
        name: 'apps',
        component: () => import('@/views/AppsView.vue'),
        meta: { title: '我的应用', perm: 'biz:openapi:portal:view' },
      },
      {
        path: 'apps/:id',
        name: 'app-detail',
        component: () => import('@/views/AppDetailView.vue'),
        meta: { title: '应用详情', perm: 'biz:openapi:portal:view' },
      },
      {
        path: 'logs',
        name: 'call-logs',
        component: () => import('@/views/CallLogsView.vue'),
        meta: { title: '调用日志', perm: 'biz:openapi:calllog:view' },
      },
      {
        path: 'quotas',
        name: 'quotas',
        component: () => import('@/views/QuotasView.vue'),
        meta: { title: '配额与用量', perm: 'biz:openapi:quota:view' },
      },
      {
        path: 'docs',
        name: 'api-docs',
        component: () => import('@/views/ApiDocsView.vue'),
        meta: { title: '接口文档', perm: 'biz:openapi:portal:view' },
      },
      {
        path: 'guide',
        name: 'guide',
        component: () => import('@/views/GuideView.vue'),
        meta: { title: '接入指引' },
      },
      {
        path: '403',
        name: 'forbidden',
        component: () => import('@/views/ForbiddenView.vue'),
        meta: { title: '无权访问' },
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/apps' },
]

const router = createRouter({
  history: createWebHashHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach(async (to) => {
  if (to.meta.public) return true
  if (!getAccessToken()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  const auth = useAuthStore()
  if (!auth.user) {
    try {
      await auth.loadUserInfo()
    } catch {
      auth.reset()
      return { name: 'login', query: { redirect: to.fullPath } }
    }
  }
  const required = to.meta.perm as string | string[] | undefined
  if (required && !auth.can(required)) {
    const perm = Array.isArray(required) ? required.join(' / ') : required
    return { name: 'forbidden', query: { from: to.fullPath, perm } }
  }
  return true
})

router.afterEach((to) => {
  const base = '丰麟云枢 · 开放平台'
  document.title = to.meta.title ? `${String(to.meta.title)} · ${base}` : base
})

export default router
