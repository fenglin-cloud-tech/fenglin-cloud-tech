<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session } from '../store'
import { USING_MOCK } from '../api'

const route = useRoute()
const router = useRouter()
const container = ref(null)
const error = ref('')
const loading = ref(true)
let moduleRef = null

const devModuleUrl = 'http://localhost:5183/src/micro.js'
const moduleUrl =
  import.meta.env.VITE_CRM_APP_URL ||
  (import.meta.env.DEV
    ? devModuleUrl
    : `${location.protocol}//${location.hostname}:5183/crm-app.js`)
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
    initialSub: String(route.query.sub || '')
  })
}

onMounted(async () => {
  try {
    moduleRef = await import(/* @vite-ignore */ moduleUrl)
    loading.value = false
    await nextTick()
    mountApp()
  } catch (e) {
    error.value = `客户域微应用加载失败：${e.message}。请确认客户域应用已在 5183 端口启动。`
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
      <div class="brand">丰麟云枢 · 客户管理</div>
      <div class="who">
        <span v-if="USING_MOCK" class="mock-tag">演示数据</span>
        <span class="tenant">{{ session.tenantName }}</span>
        <button class="btn ghost" @click="router.push('/workbench/apps')">返回应用中心</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1>丰麟云客户 · 客户 360 / 线索与商机 / 报价与合同 / 订单与履约 / 会员与营销 / 售后服务与工单 / 渠道与经销</h1>
          <p class="muted crm-app-sub" style="margin-top: 8px;">
            独立构建、独立部署的客户域微应用，由工作台按应用清单装载。客户 360、线索与商机、
            报价与合同、订单与履约、会员与营销、售后服务与工单、渠道与经销共用同一登录态、
            租户上下文与 crm:* 权限点；入口页签通过 ?tab=account|lead|quote|order|member|service|channel 直达。
          </p>
        </div>
        <span class="pill">微前端 · ESM 装载</span>
      </div>

      <div ref="container" class="micro-shell">
        <div v-if="loading" class="loading">正在装载客户域微应用…</div>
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

  .crm-app-sub,
  .page-head .pill {
    display: none;
  }
}
</style>
