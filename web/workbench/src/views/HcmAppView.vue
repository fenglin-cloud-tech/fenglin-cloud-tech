<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { session } from '../store'
import { USING_MOCK } from '../api'

const route = useRoute()
const router = useRouter()
const container = ref(null)
const error = ref('')
const loading = ref(true)
let moduleRef = null

const moduleKey = computed(() => {
  if (route.query.tab === 'attendance') return 'attendance'
  if (route.query.tab === 'recruit') return 'recruit'
  if (route.query.tab === 'performance') return 'performance'
  if (route.query.tab === 'training') return 'training'
  return 'org'
})
const pageTitle = computed(() => ({
  attendance: '丰麟云人力·考勤与排班',
  recruit: '丰麟云人力·招聘与人才',
  performance: '丰麟云人力·绩效与目标',
  training: '丰麟云人力·培训与学习',
  org: '丰麟云人力·组织人事'
}[moduleKey.value]))
const pageDesc = computed(() => ({
  attendance: '打卡、我的考勤、请假加班与异常申诉，经理团队出勤与 HR 班次排班、月度汇总与月结复用同一登录态与租户上下文。',
  recruit: '招聘需求、候选人管道、面试安排与反馈、Offer 审批与转员工，与组织人事共用员工主数据与租户权限。',
  performance: '绩效周期、目标与 OKR、自评/上级评/互评、校准与结果发布，按角色数据范围展示团队或个人视图。',
  training: '课程与课件、讲师、培训计划与预算、报名与审批、班次排课、签到学时、考试题库、证书到期提醒、培训档案与合规完成率。',
  org: '独立构建、独立部署的人力资源微应用，由工作台按应用清单装载；组织架构、编制、员工全生命周期与通讯录共用同一登录态与租户上下文。'
}[moduleKey.value]))

const devModuleUrl = 'http://localhost:5176/src/micro.js'
const moduleUrl =
  import.meta.env.VITE_HCM_APP_URL ||
  (import.meta.env.DEV
    ? devModuleUrl
    : `${location.protocol}//${location.hostname}:5176/hcm-app.js`)
const apiBase = import.meta.env.VITE_API_BASE || location.origin

async function boot() {
  loading.value = true
  error.value = ''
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
    error.value = `人力应用加载失败：${e.message}。请确认人力应用已在 5176 端口启动。`
    loading.value = false
  }
}

// 同一路由切换 ?tab 时重新挂载微应用，保证深链进入对应模块
watch(
  () => route.query.tab,
  async () => {
    try {
      moduleRef?.unmount(container.value)
    } catch {
      // 忽略卸载异常
    }
    await boot()
  }
)

onMounted(boot)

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
      <div class="brand">丰麟云枢 · {{ pageTitle.replace('丰麟云人力·', '') }}</div>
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
          <p class="muted hcm-app-sub" style="margin-top: 8px;">{{ pageDesc }}</p>
        </div>
        <span class="pill">微前端 · ESM 装载</span>
      </div>

      <div ref="container" class="micro-shell">
        <div v-if="loading" class="loading">正在装载人力应用…</div>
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

  .hcm-app-sub,
  .page-head .pill {
    display: none;
  }
}
</style>
