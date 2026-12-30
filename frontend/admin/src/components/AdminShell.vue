<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session, logout } from '../store'
import { USING_MOCK } from '../api'

const props = defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  // 计费视图沿用 active 键（plans/subscriptions/...）；未传时按路由名判定
  active: { type: String, default: '' }
})

const route = useRoute()
const router = useRouter()

const links = [
  { name: 'dashboard', label: '平台概览', to: '/dashboard' },
  // 行业套件（P5）
  { name: 'suite-catalog', label: '行业套件目录', to: '/suites' },
  { name: 'suite-provisioning', label: '租户开通向导', to: '/tenants/provision' },
  { name: 'tenant-suites', label: '租户套件管理', to: '/tenant-suites' },
  { name: 'tenant-members', label: '租户成员与角色', to: '/tenants/members' },
  // 生态控制台（P7）
  { name: 'suite-factory', label: '套件工厂', to: '/ecosystem/suite-factory' },
  { name: 'connector-console', label: '连接器控制台', to: '/ecosystem/connectors' },
  // 订阅计费（计费域）
  { name: 'billing-plans', label: '套餐与版本', to: '/billing/plans', key: 'plans' },
  { name: 'billing-subscriptions', label: '订阅管理', to: '/billing/subscriptions', key: 'subscriptions' },
  { name: 'billing-usage', label: '用量与配额', to: '/billing/usage', key: 'usage' },
  { name: 'billing-bills', label: '账单与收款', to: '/billing/bills', key: 'bills' },
  { name: 'billing-invoices', label: '发票', to: '/billing/invoices', key: 'invoices' },
  { name: 'billing-provisioning', label: '开通审批队列', to: '/billing/provisioning', key: 'provisioning' }
]

const activeName = computed(() => {
  if (route.name) {
    return route.name
  }
  return links.find(link => link.key && link.key === props.active)?.name || ''
})
const workbenchUrl =
  import.meta.env.VITE_WORKBENCH_URL || `${location.protocol}//${location.hostname}:5173`

function signOut() {
  logout()
  router.push('/login')
}
</script>

<template>
  <div>
    <header class="topbar">
      <div class="brand">丰麟云枢 · 运营管理端</div>
      <div class="who">
        <span v-if="USING_MOCK" class="mock-tag mock-badge">演示数据</span>
        <a :href="workbenchUrl" class="topbar-link">用户端</a>
        <span>{{ session.user?.displayName }}</span>
        <button class="btn ghost" @click="signOut">退出</button>
      </div>
    </header>

    <nav class="admin-nav" aria-label="管理端导航">
      <div class="admin-nav-inner">
        <router-link
          v-for="link in links"
          :key="link.name"
          :to="link.to"
          class="admin-nav-item"
          :class="{ active: activeName === link.name }"
        >
          {{ link.label }}
        </router-link>
      </div>
    </nav>

    <main class="page">
      <div class="page-head">
        <div>
          <h1 style="font-size: 22px;">{{ title }}</h1>
          <p v-if="subtitle" class="muted" style="margin-top: 8px; font-size: 13px;">{{ subtitle }}</p>
        </div>
        <div class="page-actions">
          <slot name="actions" />
        </div>
      </div>
      <slot />
    </main>
  </div>
</template>
