<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session, logout } from '../store'
import { USING_MOCK } from '../api'

defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' }
})

const route = useRoute()
const router = useRouter()

const links = [
  { name: 'dashboard', label: '平台概览', to: '/dashboard' },
  { name: 'suite-catalog', label: '行业套件目录', to: '/suites' },
  { name: 'suite-provisioning', label: '租户开通向导', to: '/tenants/provision' },
  { name: 'tenant-suites', label: '租户套件管理', to: '/tenant-suites' }
]

const activeName = computed(() => route.name)
const workbenchUrl = `${location.protocol}//${location.hostname}:5173`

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
        <span v-if="USING_MOCK" class="mock-tag">演示数据</span>
        <a :href="workbenchUrl" style="color: #9fc3dd; font-size: 13px;">用户端</a>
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
        <div style="display: flex; gap: 8px; align-items: center;">
          <slot name="actions" />
        </div>
      </div>
      <slot />
    </main>
  </div>
</template>
