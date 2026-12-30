<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { session, logout } from '../store'

const router = useRouter()
const container = ref(null)
const error = ref('')
const loading = ref(true)
let moduleRef = null

/** 微应用收到 401/令牌版本失效后：清理工作台会话并回登录页 */
function handleAuthError() {
  logout()
  if (router.currentRoute.value?.name !== 'login') {
    router.push({ name: 'login' })
  }
}

const devModuleUrl = 'http://localhost:5175/src/main.js'
const moduleUrl =
  import.meta.env.VITE_EXPENSE_APP_URL ||
  (import.meta.env.DEV
    ? devModuleUrl
    : `${location.origin}/micro/expense/expense-app.js`)
const apiBase = import.meta.env.VITE_API_BASE || location.origin

onMounted(async () => {
  try {
    moduleRef = await import(/* @vite-ignore */ moduleUrl)
    loading.value = false
    await nextTick()
    moduleRef.mount(container.value, {
      token: session.token,
      apiBase,
      tenantId: session.tenantId,
      tenantName: session.tenantName,
      userName: session.user?.displayName || '',
      onAuthError: handleAuthError
    })
  } catch (e) {
    error.value = `示例应用加载失败：${e.message}。请确认费用应用已在 5175 端口启动。`
    loading.value = false
  }
})

onBeforeUnmount(() => {
  try {
    moduleRef?.unmount(container.value)
  } catch {
    // 忽略卸载异常
  }
})
</script>

<template>
  <div>
    <header class="topbar">
      <div class="brand">丰麟云枢 · 费用报销</div>
      <div class="who">
        <span>{{ session.tenantName }}</span>
        <button class="btn ghost" @click="router.push('/workbench')">返回工作台</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1>丰麟云财务·费用报销</h1>
          <p class="muted" style="margin-top: 8px;">
            独立构建、独立部署的业务微应用，由工作台按应用清单装载；全程复用同一登录态，无二次登录。
          </p>
        </div>
        <span class="pill">微前端 · ESM 装载</span>
      </div>

      <div ref="container" class="micro-shell">
        <div v-if="loading" class="loading">正在装载业务应用…</div>
      </div>
      <p v-if="error" class="error" style="margin-top: 14px;">{{ error }}</p>
    </div>
  </div>
</template>
