<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { session, logout } from '../store'
import { USING_MOCK } from '../api'

defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  active: { type: String, default: 'plans' }
})

const router = useRouter()
const workbenchUrl =
  import.meta.env.VITE_WORKBENCH_URL || `${location.protocol}//${location.hostname}:5173`

const navItems = computed(() => [
  { key: 'plans', label: '套餐与版本', to: '/billing/plans' },
  { key: 'subscriptions', label: '订阅管理', to: '/billing/subscriptions' },
  { key: 'usage', label: '用量与配额', to: '/billing/usage' },
  { key: 'bills', label: '账单与收款', to: '/billing/bills' },
  { key: 'invoices', label: '发票', to: '/billing/invoices' },
  { key: 'provisioning', label: '开通审批队列', to: '/billing/provisioning' }
])

function signOut() {
  logout()
  router.push('/login')
}
</script>

<template>
  <div>
    <header class="topbar">
      <div class="brand">丰麟云枢 · 订阅计费控制台</div>
      <div class="who">
        <span v-if="USING_MOCK" class="mock-badge">演示数据</span>
        <span>{{ session.user?.displayName || '平台管理员' }}</span>
        <router-link to="/dashboard" class="topbar-link">运营概览</router-link>
        <a :href="workbenchUrl" class="topbar-link">用户端</a>
        <button class="btn ghost" @click="signOut">退出</button>
      </div>
    </header>

    <nav class="admin-nav" aria-label="订阅计费导航">
      <div class="admin-nav-inner">
        <router-link
          v-for="item in navItems"
          :key="item.key"
          :to="item.to"
          class="admin-nav-item"
          :class="{ active: active === item.key }"
        >
          {{ item.label }}
        </router-link>
      </div>
    </nav>

    <div class="page">
      <div class="page-head">
        <div>
          <h1 style="font-size: 22px;">{{ title }}</h1>
          <p v-if="subtitle" class="muted" style="margin-top: 8px; font-size: 13px;">
            {{ subtitle }}
          </p>
        </div>
        <div class="page-actions">
          <slot name="actions" />
          <span class="pill">微服务中台 · fl-mid-billing</span>
        </div>
      </div>
      <slot />
    </div>
  </div>
</template>
