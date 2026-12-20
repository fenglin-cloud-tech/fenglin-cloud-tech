<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session } from '../store'
import { USING_MOCK } from '../api'

const router = useRouter()
const route = useRoute()
const container = ref(null)
const error = ref('')
const loading = ref(true)
let moduleRef = null

const currentTab = computed(() =>
  (['ar', 'ap', 'budget', 'tax', 'travel', 'treasury', 'consolidation'].includes(route.query.tab) ? route.query.tab : ''))
const pageTitle = computed(() => {
  if (currentTab.value === 'ar') return '丰麟云财务·应收与收入'
  if (currentTab.value === 'ap') return '丰麟云财务·应付与结算'
  if (currentTab.value === 'budget') return '丰麟云财务·全面预算'
  if (currentTab.value === 'tax') return '丰麟云财务·税务与发票'
  if (currentTab.value === 'travel') return '丰麟云财务·商旅与差旅'
  if (currentTab.value === 'treasury') return '丰麟云财务·资金与银企'
  if (currentTab.value === 'consolidation') return '丰麟云财务·集团合并'
  return '丰麟云财务·财务会计'
})
const pageSub = computed(() => {
  if (currentTab.value === 'ar') {
    return '客户主数据、销售发票、收款核销、账龄分析、信用额度与催收提醒，共用统一登录态与权限点。'
  }
  if (currentTab.value === 'ap') {
    return '供应商主数据、采购发票、付款核销、账龄分析、预付款与结算，共用统一登录态与权限点。'
  }
  if (currentTab.value === 'budget') {
    return '预算模型与版本、按维度编制、提交审批锁定、执行数与差异分析、预算检查，共用统一登录态与权限点。'
  }
  if (currentTab.value === 'tax') {
    return '税率税码、发票池与查验登记、增值税与附加税、企业所得税预缴、税款缴纳与税务台账，共用统一登录态与权限点。'
  }
  if (currentTab.value === 'travel') {
    return '出差申请与审批、差旅标准对照、机票酒店用车预订与改签取消、月度对账与回写报销，共用统一登录态与权限点。'
  }
  if (currentTab.value === 'treasury') {
    return '银行账户、资金计划、收付款指令与银企直连执行、头寸与余额、票据管理与资金归集，共用统一登录态与权限点。'
  }
  if (currentTab.value === 'consolidation') {
    return '合并架构与持股、内部交易对账、抵消分录编制与过账、合并三表与多口径披露，共用统一登录态与权限点。'
  }
  return '独立构建、独立部署的财务会计微应用，由工作台按应用清单装载；科目、凭证、期间与报表共用同一登录态、租户上下文与权限点，制单/审核/记账三权分离。'
})

const devModuleUrl = 'http://localhost:5177/src/micro.js'
const moduleUrl =
  import.meta.env.VITE_FIN_APP_URL ||
  (import.meta.env.DEV
    ? devModuleUrl
    : `${location.protocol}//${location.hostname}:5177/fin-app.js`)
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
      mock: USING_MOCK,
      initialTab: currentTab.value
    })
  } catch (e) {
    error.value = `财务会计应用加载失败：${e.message}。请确认财务应用已在 5177 端口启动。`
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
      <div class="brand">丰麟云枢 · 财务会计</div>
      <div class="who">
        <span v-if="USING_MOCK" class="mock-tag">演示数据</span>
        <span class="tenant">{{ session.tenantName }}</span>
        <button class="btn ghost" @click="router.push('/workbench/apps')">返回应用中心</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1>{{ pageTitle }}</h1>
          <p class="muted fin-app-sub" style="margin-top: 8px;">
            {{ pageSub }}
          </p>
        </div>
        <span class="pill">微前端 · ESM 装载</span>
      </div>

      <div ref="container" class="micro-shell">
        <div v-if="loading" class="loading">正在装载财务会计应用…</div>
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

  .fin-app-sub,
  .page-head .pill {
    display: none;
  }
}
</style>
