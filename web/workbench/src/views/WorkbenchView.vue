<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../api'
import { session, hasPermission } from '../store'
import { workbench, refreshSummary, refreshEntitlements } from '../workbench-store'
import AppShell from '../components/AppShell.vue'
import StatusState from '../components/StatusState.vue'
import { formatRelative } from '../format'
import { kpisForUnits, unitCoverageOf } from '../suite/derive'

const loading = ref(true)
const error = ref('')
const activities = ref([])

const summary = computed(() => workbench.summary)
const installedUnits = computed(() => workbench.entitlements?.units || [])
const industryCoverage = computed(() => unitCoverageOf(installedUnits.value))
// 行业首页 KPI 完全由已安装套件单元推导，页面不写死任何行业
const industryKpis = computed(() => kpisForUnits(installedUnits.value, 6))
const industryLabel = computed(() =>
  industryCoverage.value.suites.map(suite => suite.suiteName).join(' · ')
)

const greeting = computed(() => {
  const hour = Number(new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    hour: 'numeric',
    hour12: false
  }).format(new Date()))
  if (hour < 6) return '凌晨好'
  if (hour < 12) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const today = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long'
}).format(new Date())

const quickLinks = computed(() => {
  const links = [
    { label: '提交报销单', desc: '丰麟云财务·费用报销', to: '/apps/expense', tag: 'EXP' },
    { label: '处理我的待办', desc: '审批、会签与系统任务', to: '/workbench/todos', tag: 'TODO' },
    { label: '查看未读消息', desc: '审批提醒与平台公告', to: '/workbench/messages', tag: 'MSG' },
    { label: '浏览应用中心', desc: '已订阅与可开通应用', to: '/workbench/apps', tag: 'APPS' },
    { label: '订阅与用量', desc: '当前套餐、席位与发票', to: '/workbench/billing', tag: 'BILL' }
  ]
  // 订阅与用量按计费读权限展示，员工不展示
  return links.filter(link => link.tag !== 'BILL' || hasPermission('billing:read'))
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [, activityData] = await Promise.all([
      refreshSummary(),
      refreshEntitlements(),
      api.workbenchActivities(session.token, 5).catch(() => ({ items: [] }))
    ])
    activities.value = activityData?.items || []
  } catch (e) {
    error.value = e.message || '工作台数据加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

<template>
  <AppShell
    active="home"
    :title="`${greeting}，${session.user?.displayName || '同事'}`"
    :subtitle="`${session.tenantName} · ${today}｜单一入口聚合全部已订阅产品`"
  >
    <StatusState v-if="loading" state="loading" title="正在加载工作台数据…" />

    <template v-else>
      <div v-if="error" class="notice-bar">
        <span class="notice-tag">降级</span>
        <span>
          统一待办与消息聚合服务暂未接入：{{ error }}。快捷入口与费用应用不受影响；
          本地可用 <code>?mock=1</code> 预览完整交互。
        </span>
        <button class="btn small" type="button" @click="load">重试</button>
      </div>

      <section class="home-grid">
        <router-link to="/workbench/todos" class="home-card card-todo">
          <div class="home-card-head">
            <h2>待办</h2>
            <span class="tag tone-warn">{{ summary?.unreadTodoCount || 0 }} 条未读</span>
          </div>
          <div class="home-number">{{ summary?.pendingTodoCount || 0 }}</div>
          <p class="muted home-card-desc">待处理事项，聚合费用审批与系统待办</p>
          <div class="breakdown">
            <span>费用审批 <b>{{ summary?.todoByType?.EXPENSE_APPROVAL || 0 }}</b></span>
            <span>系统待办 <b>{{ summary?.todoByType?.SYSTEM_TASK || 0 }}</b></span>
          </div>
          <span class="card-link">进入待办中心 →</span>
        </router-link>

        <router-link to="/workbench/messages" class="home-card card-message">
          <div class="home-card-head">
            <h2>消息</h2>
            <span class="tag soft">{{ summary?.unreadMessageCount || 0 }} 条未读</span>
          </div>
          <div class="home-number">{{ summary?.unreadMessageCount || 0 }}</div>
          <p class="muted home-card-desc">审批提醒、系统通知、平台公告与安全提醒</p>
          <div class="breakdown">
            <span>审批 <b>{{ summary?.messageByCategory?.APPROVAL || 0 }}</b></span>
            <span>公告 <b>{{ summary?.messageByCategory?.ANNOUNCEMENT || 0 }}</b></span>
            <span>安全 <b>{{ summary?.messageByCategory?.SECURITY || 0 }}</b></span>
          </div>
          <span class="card-link">进入消息中心 →</span>
        </router-link>

        <router-link to="/workbench/apps" class="home-card card-apps">
          <div class="home-card-head">
            <h2>应用</h2>
            <span class="tag soft">{{ summary?.subscribedAppCount || 0 }} 个已订阅</span>
          </div>
          <div class="home-number">{{ summary?.subscribedAppCount || 0 }}</div>
          <p class="muted home-card-desc">财务、人力、供应链、客户、项目、协同、合同与数据</p>
          <div class="breakdown">
            <span>已订阅 <b>{{ summary?.subscribedAppCount || 0 }}</b></span>
            <span>可开通 <b>{{ summary?.availableAppCount || 0 }}</b></span>
          </div>
          <span class="card-link">进入应用中心 →</span>
        </router-link>
      </section>

      <section v-if="industryKpis.length" class="card kpi-section">
        <div class="section-head">
          <h2>行业 KPI</h2>
          <span class="muted">
            {{ industryLabel }} · 已安装 {{ industryCoverage.unitCount }} 个业务单元 ·
            {{ industryCoverage.appCount }} 个应用入口
          </span>
        </div>
        <div class="kpi-grid">
          <article v-for="kpi in industryKpis" :key="kpi.kpiCode" class="kpi-card">
            <div class="kpi-top">
              <span class="tag soft">{{ kpi.suiteName }}</span>
              <span class="muted kpi-code">{{ kpi.kpiCode }}</span>
            </div>
            <h3 class="kpi-name">{{ kpi.name }}</h3>
            <div class="kpi-value">
              <span class="kpi-target">{{ kpi.target }}</span>
              <span class="muted kpi-target-label">目标值</span>
            </div>
            <p class="muted kpi-formula">{{ kpi.formula }}</p>
            <div class="kpi-foot">
              <span class="muted">{{ (kpi.dimensions || []).join(' · ') }}</span>
              <router-link to="/apps/bi?tab=dashboard" class="kpi-link">驾驶舱 →</router-link>
            </div>
          </article>
        </div>
        <p class="muted kpi-note">
          指标来自已安装套件的 KPI 模板（suite_kpi_template 的 kpiCode/name/formula/datasetCode/dimensions/target）。
          04 契约未定义用户端指标读数接口，本期展示模板口径与目标值；实时值由 BI 驾驶舱物化后接入。
        </p>
      </section>

      <div class="home-columns">
        <section class="card quick-card">
          <div class="section-head">
            <h2>快捷入口</h2>
            <span class="muted">按角色与权限展示</span>
          </div>
          <div class="quick-grid">
            <router-link v-for="link in quickLinks" :key="link.to" :to="link.to" class="quick-item">
              <span class="quick-tag">{{ link.tag }}</span>
              <div>
                <strong>{{ link.label }}</strong>
                <p class="muted">{{ link.desc }}</p>
              </div>
              <span class="quick-arrow" aria-hidden="true">→</span>
            </router-link>
          </div>
        </section>

        <section class="card activity-card">
          <div class="section-head">
            <h2>最近动态</h2>
            <span class="muted">跨应用操作流</span>
          </div>
          <ul v-if="activities.length" class="activity-list">
            <li v-for="item in activities" :key="item.id">
              <span class="activity-dot" aria-hidden="true"></span>
              <div class="activity-main">
                <div class="activity-text">{{ item.actor }} {{ item.action }}</div>
                <div class="muted activity-meta">
                  {{ item.appName }} · {{ formatRelative(item.occurredAt) }}
                </div>
              </div>
            </li>
          </ul>
          <p v-else class="muted activity-empty">暂无动态，完成一次审批或提交报销后会出现在这里。</p>
        </section>
      </div>

      <p class="muted footnote">
        工作台聚合数据来自中台统一待办与消息服务；应用入口由租户订阅与权限共同决定，管理端为独立部署单元。
      </p>
    </template>
  </AppShell>
</template>
