<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { session } from '../store'
import { USING_MOCK } from '../api'

const router = useRouter()
const container = ref(null)
const error = ref('')
const loading = ref(true)
let moduleRef = null

const devModuleUrl = 'http://localhost:5179/src/micro.js'
const moduleUrl =
  import.meta.env.VITE_GRC_APP_URL ||
  (import.meta.env.DEV
    ? devModuleUrl
    : `${location.protocol}//${location.hostname}:5179/grc-app.js`)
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
      permissions: session.permissions,
      roles: session.roles,
      mock: USING_MOCK
    })
  } catch (e) {
    error.value = `治理、风险与合规应用加载失败：${e.message}。请确认合同应用已在 5179 端口启动。`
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
      <div class="brand">丰麟云枢 · 治理、风险与合规</div>
      <div class="who">
        <span v-if="USING_MOCK" class="mock-tag">演示数据</span>
        <span class="tenant">{{ session.tenantName }}</span>
        <button class="btn ghost" @click="router.push('/workbench/apps')">返回应用中心</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1>丰麟云合同 · 法务与内控审计</h1>
          <p class="muted grc-app-sub" style="margin-top: 8px;">
            独立构建、独立部署的治理微应用，由工作台按应用清单装载；合同全生命周期、法务与诉讼、
            内控与审计共用同一登录态、租户上下文与权限点，支持
            <code>/apps/grc?tab=legal</code> 与 <code>/apps/grc?tab=audit</code> 深链。
          </p>
        </div>
        <span class="pill">微前端 · ESM 装载</span>
      </div>

      <div ref="container" class="micro-shell">
        <div v-if="loading" class="loading">正在装载治理、风险与合规应用…</div>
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

  .grc-app-sub,
  .page-head .pill {
    display: none;
  }
}
</style>
