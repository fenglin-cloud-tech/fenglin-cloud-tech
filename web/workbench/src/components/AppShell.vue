<script setup>
import { computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { session, logout, hasPermission } from '../store'
import { workbench, refreshSummary, resetWorkbench } from '../workbench-store'
import { USING_MOCK } from '../api'
import GlobalSearch from './GlobalSearch.vue'

defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  active: { type: String, default: 'home' }
})

const router = useRouter()

const navItems = computed(() => {
  const items = [
    { key: 'home', label: '工作台', to: '/workbench', badge: 0 },
    { key: 'search', label: '全局搜索', to: '/workbench/search', badge: 0 },
    { key: 'todos', label: '待办中心', to: '/workbench/todos', badge: workbench.summary?.unreadTodoCount || 0 },
    { key: 'messages', label: '消息中心', to: '/workbench/messages', badge: workbench.summary?.unreadMessageCount || 0 },
    { key: 'apps', label: '应用中心', to: '/workbench/apps', badge: 0 },
    { key: 'billing', label: '订阅与用量', to: '/workbench/billing', badge: 0 }
  ]
  // 订阅与用量只对具备计费读权限的角色展示（员工无 billing:read）
  return items.filter(item => item.key !== 'billing' || hasPermission('billing:read'))
})

onMounted(() => {
  refreshSummary({ silent: true }).catch(() => {})
})

function signOut() {
  logout()
  resetWorkbench()
  router.push('/login')
}
</script>

<template>
  <div class="shell">
    <header class="topbar">
      <div class="topbar-left">
        <div class="brand">丰麟云枢</div>
        <span class="brand-sub">统一工作台</span>
      </div>
      <GlobalSearch />
      <div class="who">
        <span v-if="USING_MOCK" class="mock-tag">演示数据</span>
        <span class="tenant">{{ session.tenantName || '未选择租户' }}</span>
        <router-link class="who-link" to="/tenants">切换租户</router-link>
        <span>{{ session.user?.displayName }}</span>
        <button class="btn ghost" @click="signOut">退出</button>
      </div>
    </header>

    <nav class="shell-nav" aria-label="工作台导航">
      <div class="shell-nav-inner">
        <router-link
          v-for="item in navItems"
          :key="item.key"
          :to="item.to"
          class="nav-item"
          :class="{ active: active === item.key }"
        >
          {{ item.label }}
          <span v-if="item.badge" class="nav-badge">{{ item.badge > 99 ? '99+' : item.badge }}</span>
        </router-link>
      </div>
    </nav>

    <main class="page">
      <div class="page-head">
        <div>
          <h1>{{ title }}</h1>
          <p v-if="subtitle" class="muted page-sub">{{ subtitle }}</p>
        </div>
        <div class="page-actions">
          <slot name="actions" />
        </div>
      </div>
      <slot />
    </main>
  </div>
</template>
