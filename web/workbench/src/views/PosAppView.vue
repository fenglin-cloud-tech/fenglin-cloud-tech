<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session, logout } from '../store'
import { USING_MOCK } from '../api'

const route = useRoute()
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

const devModuleUrl = 'http://localhost:5190/src/micro.js'
const moduleUrl =
  import.meta.env.VITE_POS_APP_URL ||
  (import.meta.env.DEV
    ? devModuleUrl
    : `${location.origin}/micro/pos/pos-app.js`)
const apiBase = import.meta.env.VITE_API_BASE || location.origin

function mountApp() {
  if (!moduleRef || !container.value) {
    return
  }
  try {
    moduleRef.unmount()
  } catch {
    // 忽略卸载异常
  }
  container.value.innerHTML = ''
  moduleRef.mount(container.value, {
    token: session.token,
    apiBase,
    tenantId: session.tenantId,
    tenantName: session.tenantName,
    userName: session.user?.displayName || '',
    permissions: session.permissions,
    roles: session.roles,
    mock: USING_MOCK,
    initialTab: String(route.query.tab || ''),
    initialSub: String(route.query.sub || ''),
    onAuthError: handleAuthError
  })
}

onMounted(async () => {
  try {
    moduleRef = await import(/* @vite-ignore */ moduleUrl)
    loading.value = false
    await nextTick()
    mountApp()
  } catch (e) {
    error.value = `零售 POS 微应用加载失败：${e.message}。请确认零售 POS 应用已在 5190 端口启动。`
    loading.value = false
  }
})

watch(() => [route.query.tab, route.query.sub], async () => {
  if (!moduleRef) {
    return
  }
  await nextTick()
  mountApp()
})

onBeforeUnmount(() => {
  try {
    moduleRef?.unmount()
  } catch {
    // 忽略卸载异常
  }
})
</script>

<template>
  <div>
    <header class="topbar">
      <div class="brand">丰麟云枢 · 零售 POS</div>
      <div class="who">
        <span v-if="USING_MOCK" class="mock-tag">演示数据</span>
        <span class="tenant">{{ session.tenantName }}</span>
        <button class="btn ghost" @click="router.push('/workbench/apps')">返回应用中心</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1>丰麟云零售 · 门店收银与全渠道履约</h1>
          <p class="muted" style="margin-top: 8px;">
            收银台、促销与分摊、全渠道履约、门店库存共用同一登录态、租户上下文与 crm:* 权限点，
            由工作台按应用清单装载；入口页签通过 ?tab=pos|promo|omni|stock 直达（pos 为收银台别名）。
          </p>
        </div>
        <span class="pill">微前端 · ESM 装载</span>
      </div>

      <div ref="container" class="micro-shell">
        <div v-if="loading" class="loading">正在装载零售 POS 微应用…</div>
      </div>
      <p v-if="error" class="error" style="margin-top: 14px;">{{ error }}</p>
    </div>
  </div>
</template>

<style scoped>
@media (max-width: 720px) {
  .topbar {
    padding: 0 12px;
  }

  .topbar .brand {
    font-size: 13px;
    letter-spacing: 1px;
    white-space: nowrap;
  }

  .who {
    gap: 8px;
  }

  .who .tenant {
    display: none;
  }

  .who .btn {
    padding: 6px 10px;
    font-size: 12px;
    white-space: nowrap;
  }

  .mock-tag {
    white-space: nowrap;
  }

  .page-head {
    margin-bottom: 14px;
  }

  .page-head .pill {
    display: none;
  }
}
</style>
