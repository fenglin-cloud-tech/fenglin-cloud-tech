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

const devModuleUrl = 'http://localhost:5188/src/micro.js'
const moduleUrl =
  import.meta.env.VITE_CLN_APP_URL ||
  (import.meta.env.DEV
    ? devModuleUrl
    : `${location.origin}/micro/cln/cln-app.js`)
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
    mock: USING_MOCK
  })
}

onMounted(async () => {
  try {
    moduleRef = await import(/* @vite-ignore */ moduleUrl)
    loading.value = false
    await nextTick()
    mountApp()
  } catch (e) {
    error.value = `医疗门诊微应用加载失败：${e.message}。请确认医疗门诊应用已在 5188 端口启动。`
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
      <div class="brand">丰麟云枢 · 医疗门诊</div>
      <div class="who">
        <span v-if="USING_MOCK" class="mock-tag">演示数据</span>
        <span class="tenant">{{ session.tenantName }}</span>
        <button class="btn ghost" @click="router.push('/workbench/apps')">返回应用中心</button>
      </div>
    </header>

    <div class="page cln-host-page">
      <div class="page-head">
        <div>
          <h1>丰麟云医疗 · 门诊诊疗</h1>
          <p class="muted cln-app-sub" style="margin-top: 8px;">
            独立构建、独立部署的医疗门诊微应用，由工作台按应用清单装载。患者主索引与查重合并、
            号源与挂号、签到分诊叫号、医嘱与门诊病历、检验影像结果、医疗收费与医保结算共用同一
            登录态、租户上下文与 cln:* / fin:medical:* 权限点；入口页签通过
            ?tab=overview|patient|registration|visit|emr|results|charge|insurance 直达。
          </p>
        </div>
        <span class="pill">微前端 · ESM 装载</span>
      </div>

      <div ref="container" class="micro-shell">
        <div v-if="loading" class="loading">正在装载医疗门诊微应用…</div>
      </div>
      <p v-if="error" class="error" style="margin-top: 14px;">{{ error }}</p>
    </div>
  </div>
</template>

<style>
/* 门诊收费与医保明细列多，工作台内嵌时放宽页面容器，避免金额分段被压缩 */
.page.cln-host-page {
  max-width: 1520px;
}
</style>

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

  .cln-app-sub,
  .page-head .pill {
    display: none;
  }
}
</style>
