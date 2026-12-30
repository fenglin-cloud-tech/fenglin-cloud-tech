<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { session, applyTenant, logout } from '../store'

const router = useRouter()
const loadingId = ref('')
const error = ref('')

const roleLabels = {
  PLATFORM_ADMIN: '平台管理员',
  TENANT_ADMIN: '租户管理员',
  EMPLOYEE: '员工'
}

async function select(tenant) {
  error.value = ''
  loadingId.value = tenant.tenantId
  try {
    const data = await api.switchTenant(tenant.tenantId, session.token)
    applyTenant(data)
    // 深链回跳：登录前访问的目标页在选租户后继续
    const redirect = sessionStorage.getItem('fl.redirect')
    sessionStorage.removeItem('fl.redirect')
    router.push(redirect && redirect.startsWith('/') ? redirect : '/workbench')
  } catch (e) {
    error.value = e.message
  } finally {
    loadingId.value = ''
  }
}

function signOut() {
  logout()
  router.push('/login')
}
</script>

<template>
  <div>
    <header class="topbar">
      <div class="brand">丰麟云枢 · 选择租户</div>
      <div class="who">
        <span>{{ session.user?.displayName }}</span>
        <button class="btn ghost" @click="signOut">退出</button>
      </div>
    </header>

    <div class="page" style="max-width: 860px;">
      <div class="page-head">
        <div>
          <h1>选择要进入的租户</h1>
          <p class="muted" style="margin-top: 8px;">
            租户是数据与配置的隔离单位，切换租户将重新签发带租户上下文的访问令牌。
          </p>
        </div>
      </div>

      <div class="error" style="margin-bottom: 12px;">{{ error }}</div>

      <div class="tenant-grid">
        <div
          v-for="tenant in session.tenants"
          :key="tenant.tenantId"
          class="tenant-card"
          @click="select(tenant)"
        >
          <h3>{{ tenant.tenantName }}</h3>
          <div class="muted" style="font-size: 13px; margin-bottom: 12px;">{{ tenant.tenantId }}</div>
          <span v-for="role in tenant.roles" :key="role" class="pill" style="margin-right: 6px;">
            {{ roleLabels[role] || role }}
          </span>
          <div style="margin-top: 16px; font-size: 13px; color: var(--teal);">
            {{ loadingId === tenant.tenantId ? '正在切换…' : '进入租户 →' }}
          </div>
        </div>
      </div>

      <p v-if="!session.tenants.length" class="muted">当前账号未加入任何租户，请联系租户管理员。</p>
    </div>
  </div>
</template>
