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

const devModuleUrl = 'http://localhost:5180/src/micro.js'
const moduleUrl =
  import.meta.env.VITE_PAY_APP_URL ||
  (import.meta.env.DEV
    ? devModuleUrl
    : `${location.protocol}//${location.hostname}:5180/pay-app.js`)
const apiBase = import.meta.env.VITE_API_BASE || location.origin
// 工作台演示账号的 mock 令牌以 mock-token- 开头；深链进入 /apps/pay 时仍按演示数据装载
const mockMode = USING_MOCK || String(session.token || '').startsWith('mock-token-')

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
      mock: mockMode
    })
  } catch (e) {
    error.value = `薪酬与个税应用加载失败：${e.message}。请确认薪酬应用已在 5180 端口启动。`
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
      <div class="brand">丰麟云枢 · 薪酬与个税</div>
      <div class="who">
        <span v-if="mockMode" class="mock-tag">演示数据</span>
        <span class="tenant">{{ session.tenantName }}</span>
        <button class="btn ghost" @click="router.push('/workbench/apps')">返回应用中心</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1>丰麟云人力·薪酬与个税</h1>
          <p class="muted pay-app-sub" style="margin-top: 8px;">
            独立构建、独立部署的薪酬微应用，由工作台按应用清单装载；薪酬看板、薪资档案、薪资项目与社保、
            算薪向导、工资表、工资条、个税明细与银行代发共用同一登录态、租户上下文与权限点。
          </p>
        </div>
        <span class="pill">微前端 · ESM 装载</span>
      </div>

      <div ref="container" class="micro-shell">
        <div v-if="loading" class="loading">正在装载薪酬与个税应用…</div>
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

  .pay-app-sub,
  .page-head .pill {
    display: none;
  }
}
</style>
