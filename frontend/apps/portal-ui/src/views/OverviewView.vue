<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, type Component } from 'vue'
import {
  Aim,
  AlarmClock,
  Bell,
  Box,
  Calendar,
  ChatDotRound,
  Clock,
  Cpu,
  DataAnalysis,
  Document,
  Finished,
  Flag,
  Money,
  Promotion,
  Reading,
  Share,
  Stamp,
  Tickets,
  TrendCharts,
  UserFilled,
  VideoCamera,
  Warning,
} from '@element-plus/icons-vue'
import {
  collabApi,
  crmApi,
  financeApi,
  intelligenceApi,
  legalApi,
  rndApi,
  serviceApi,
  talentApi,
} from '@fenglin/api-client'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'
import PortalStatCard from '@/components/PortalStatCard.vue'

type StatValue = number | string
type GroupKey =
  | 'platform'
  | 'crm'
  | 'collab'
  | 'talent'
  | 'finance'
  | 'rnd'
  | 'service'
  | 'legal'
  | 'intelligence'

interface WorkbenchModule {
  key: string
  group: GroupKey
  label: string
  hint: string
  /** 与后端 Controller 的 PermissionGuard 实际校验码一致；数组表示任一命中。 */
  perm: string | string[]
  icon: Component
  tone?: 'warning'
  load: () => Promise<StatValue>
}

const groups: Array<{ key: GroupKey; label: string }> = [
  { key: 'platform', label: '平台公共' },
  { key: 'crm', label: '域A 客户与增长（CRM）' },
  { key: 'collab', label: '域B 协作与办公（Collab）' },
  { key: 'talent', label: '域C 组织与人才（Talent）' },
  { key: 'finance', label: '域D 财务与经营（Finance）' },
  { key: 'rnd', label: '域E 研发效能（R&D）' },
  { key: 'service', label: '域F 服务与运营（Service）' },
  { key: 'legal', label: '域G 法务与风控（Legal）' },
  { key: 'intelligence', label: '域H 智能与洞察（Intelligence）' },
]

const LIST_CAP = 100

function monthKey() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

function upcomingRange(days = 7) {
  const start = new Date()
  const end = new Date(start.getTime() + days * 24 * 60 * 60 * 1000)
  return { startTime: start.toISOString(), endTime: end.toISOString() }
}

// 后端部分自助接口返回数组而非分页对象，按单页上限统计并显式标注 100+，避免伪造精确总数。
function listCount(items: unknown[]): StatValue {
  return items.length >= LIST_CAP ? `${LIST_CAP}+` : items.length
}

const modules: WorkbenchModule[] = [
  // ---------- 平台公共 ----------
  {
    key: 'platform-todos',
    group: 'platform',
    label: '我的待办',
    hint: '协作工作台未完成待办',
    perm: 'biz:collab:workbench:personal',
    icon: Finished,
    load: async () => (await collabApi.workbench.todos({ status: 'OPEN', page: 1, size: 1 })).total,
  },
  {
    key: 'platform-notifications',
    group: 'platform',
    label: '未读通知',
    hint: '通知中心未读消息',
    perm: 'biz:collab:workbench:personal',
    icon: Bell,
    tone: 'warning',
    load: async () => (await collabApi.workbench.unreadCount()).unread ?? 0,
  },
  {
    key: 'platform-approvals',
    group: 'platform',
    label: '待我审批',
    hint: '当前流转到我的审批任务',
    perm: 'biz:collab:approval:read',
    icon: Stamp,
    load: async () => (await collabApi.approvals.myTasks()).length,
  },
  {
    key: 'platform-schedule',
    group: 'platform',
    label: '未来 7 天日程',
    hint: '本人日历与受邀日程',
    perm: 'biz:collab:calendar:self:read',
    icon: Calendar,
    load: async () => (await collabApi.calendar.myEvents({ ...upcomingRange(), invitedOnly: false })).length,
  },

  // ---------- 域A CRM ----------
  {
    key: 'leads',
    group: 'crm',
    label: '我的线索',
    hint: '待跟进与已分配',
    perm: 'crm:lead:self:view',
    icon: Aim,
    load: async () => (await crmApi.leads.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'customers',
    group: 'crm',
    label: '我的客户',
    hint: '负责人为当前账号',
    perm: 'crm:customer:self:view',
    icon: UserFilled,
    load: async () => (await crmApi.customers.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'opportunities',
    group: 'crm',
    label: '我的商机',
    hint: '进行中与已赢单',
    perm: 'crm:opportunity:self:view',
    icon: TrendCharts,
    load: async () => (await crmApi.opportunities.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'quotations',
    group: 'crm',
    label: '我的报价',
    hint: '含审批中',
    perm: 'crm:quotation:self:view',
    icon: Tickets,
    load: async () => (await crmApi.quotations.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'contracts',
    group: 'crm',
    label: '我的合同',
    hint: '按合同负责人过滤',
    perm: 'crm:contract:self:view',
    icon: Document,
    load: async () => (await crmApi.contracts.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'reminders',
    group: 'crm',
    label: '回款提醒',
    hint: '近 30 天到期或已逾期',
    perm: 'crm:payment:self:view',
    icon: AlarmClock,
    tone: 'warning',
    load: async () => (await crmApi.payments.myReminders({ upcoming_days: 30, page: 1, size: 1 })).total,
  },

  // ---------- 域B Collab ----------
  {
    key: 'collab-docs',
    group: 'collab',
    label: '我的文档',
    hint: '本人创建的协作文档',
    perm: 'biz:collab:doc:self:read',
    icon: Document,
    load: async () => (await collabApi.docs.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'collab-im',
    group: 'collab',
    label: '未读消息',
    hint: '本人所在会话未读数',
    perm: 'biz:collab:im:self:chat',
    icon: ChatDotRound,
    tone: 'warning',
    load: async () => {
      const summary = await collabApi.im.unreadSummary()
      return summary.unread_total ?? summary.unreadTotal ?? 0
    },
  },
  {
    key: 'collab-okr',
    group: 'collab',
    label: '我的 OKR',
    hint: '本人负责的目标',
    perm: 'biz:collab:okr:self:read',
    icon: Flag,
    load: async () => (await collabApi.okr.myObjectives()).length,
  },
  {
    key: 'collab-meetings',
    group: 'collab',
    label: '待响应会议',
    hint: '受邀且尚未回复',
    perm: 'biz:collab:meeting:join',
    icon: VideoCamera,
    load: async () => (await collabApi.meetings.invites({ response: 'PENDING', page: 1, size: 1 })).total,
  },

  // ---------- 域C Talent ----------
  {
    key: 'talent-attendance',
    group: 'talent',
    label: '本月迟到',
    hint: '本人本月考勤迟到天数',
    perm: ['talent:attendance:view', 'talent:self:attendance:view'],
    icon: Clock,
    tone: 'warning',
    load: async () => (await talentApi.attendance.my({ month: monthKey() })).late_days,
  },
  {
    key: 'talent-leave',
    group: 'talent',
    label: '我的请假',
    hint: '已提交的请假申请',
    perm: ['talent:leave:view', 'talent:self:leave:view'],
    icon: Calendar,
    load: async () => (await talentApi.leave.myRequests({ page: 1, size: 1 })).total,
  },
  {
    key: 'talent-payslip',
    group: 'talent',
    label: '我的薪酬单',
    hint: '本人工资条记录',
    perm: 'talent:self:payroll:view',
    icon: Money,
    load: async () => (await talentApi.payroll.mySlips({ page: 1, size: 1 })).total,
  },
  {
    key: 'talent-performance',
    group: 'talent',
    label: '我的绩效',
    hint: '当前周期绩效目标',
    perm: 'talent:self:performance:view',
    icon: TrendCharts,
    load: async () => (await talentApi.performance.my()).goals.length,
  },
  {
    key: 'talent-training',
    group: 'talent',
    label: '培训学习',
    hint: '本人报名与学习记录',
    perm: 'talent:self:training:view',
    icon: Reading,
    load: async () => (await talentApi.training.myEnrollments({ page: 1, size: 1 })).total,
  },
  {
    key: 'talent-flow',
    group: 'talent',
    label: '内部机会',
    hint: '活水市场在招岗位',
    perm: 'biz:talent:flow:market',
    icon: Promotion,
    load: async () => (await talentApi.flow.market({ page: 1, size: 1 })).total,
  },

  // ---------- 域D Finance ----------
  {
    key: 'finance-expenses',
    group: 'finance',
    label: '我的报销',
    hint: '本人提交的报销单',
    perm: 'biz:finance:expense:submit',
    icon: Tickets,
    load: async () => listCount(await financeApi.expenses.my({ page: 1, size: LIST_CAP })),
  },
  {
    key: 'finance-timesheets',
    group: 'finance',
    label: '我的工时',
    hint: '本人填报的项目工时',
    perm: 'biz:finance:timesheet:submit',
    icon: Clock,
    load: async () => listCount(await financeApi.projects.myTimesheets({ page: 1, size: LIST_CAP })),
  },
  {
    key: 'finance-carbon',
    group: 'finance',
    label: '碳活动填报',
    hint: '本人填报的碳活动',
    perm: 'biz:finance:carbon:submit',
    icon: Flag,
    load: async () => listCount(await financeApi.carbon.myActivities({ page: 1, size: LIST_CAP })),
  },

  // ---------- 域E R&D ----------
  {
    key: 'rnd-tasks',
    group: 'rnd',
    label: '我的任务',
    hint: '指派给本人的研发任务',
    perm: 'biz:devops:task:self:view',
    icon: Finished,
    load: async () => listCount(await rndApi.tasks.my({ page: 1, size: LIST_CAP })),
  },
  {
    key: 'rnd-worklogs',
    group: 'rnd',
    label: '工时填报',
    hint: '本人研发工时日志',
    perm: 'biz:devops:worklog:self:view',
    icon: Clock,
    load: async () => listCount(await rndApi.worklogs.my({ page: 1, size: LIST_CAP })),
  },
  {
    key: 'rnd-defects',
    group: 'rnd',
    label: '缺陷提报',
    hint: '本人上报或指派的缺陷',
    perm: 'biz:devops:defect:self:view',
    icon: Warning,
    load: async () => listCount(await rndApi.defects.my({ page: 1, size: LIST_CAP })),
  },
  {
    key: 'rnd-contribution',
    group: 'rnd',
    label: '我的贡献',
    hint: '本人研发贡献度记录',
    perm: 'biz:devops:contribution:self:view',
    icon: TrendCharts,
    load: async () => listCount(await rndApi.metrics.myContributions({ page: 1, size: LIST_CAP })),
  },

  // ---------- 域F Service ----------
  {
    key: 'service-tickets',
    group: 'service',
    label: '我的工单',
    hint: '本人提交的服务工单',
    perm: 'biz:service:self:view',
    icon: Tickets,
    load: async () => (await serviceApi.tickets.myTickets({ page: 1, size: 1 })).total,
  },
  {
    key: 'service-assets',
    group: 'service',
    label: '我的资产',
    hint: '本人领用的 IT 资产',
    perm: 'service:asset:self:view',
    icon: Box,
    load: async () => (await serviceApi.assets.myAssets({ page: 1, size: 1 })).total,
  },

  // ---------- 域G Legal ----------
  {
    key: 'legal-contracts',
    group: 'legal',
    label: '我的合同',
    hint: '本人负责或参与的法务合同',
    perm: ['legal:contract:view', 'legal:contract:view:self'],
    icon: Document,
    load: async () => (await legalApi.contracts.list({ page: 1, size: 1 })).total,
  },
  {
    key: 'legal-sign',
    group: 'legal',
    label: '签署任务',
    hint: '待本人处理的签署任务',
    perm: 'legal:sign:self:execute',
    icon: Finished,
    load: async () => (await legalApi.sign.tasks({ page: 1, size: 1 })).total,
  },
  {
    key: 'legal-seal',
    group: 'legal',
    label: '用印申请',
    hint: '用印申请与执行记录',
    perm: 'legal:seal:apply',
    icon: Stamp,
    load: async () => (await legalApi.sealApplications.list({ page: 1, size: 1 })).total,
  },
  {
    key: 'legal-dlp',
    group: 'legal',
    label: '数据放行',
    hint: '数据放行申请记录',
    perm: 'legal:dlp:release:view',
    icon: Share,
    load: async () => (await legalApi.dlp.releases({ page: 1, size: 1 })).total,
  },
  {
    key: 'legal-evidence',
    group: 'legal',
    label: '我的存证',
    hint: '合同与签署存证记录',
    perm: 'legal:evidence:view',
    icon: Warning,
    load: async () => (await legalApi.evidences.list({ page: 1, size: 1 })).total,
  },

  // ---------- 域H Intelligence ----------
  {
    key: 'ai-chat',
    group: 'intelligence',
    label: 'AI 会话',
    hint: '本人 Copilot 会话数',
    perm: 'ai:chat:use',
    icon: ChatDotRound,
    load: async () => (await intelligenceApi.copilot.conversations({ page: 1, size: 1 })).total,
  },
  {
    key: 'ai-dashboard',
    group: 'intelligence',
    label: '数据看板',
    hint: '可访问的 BI 看板',
    perm: 'ai:bi:view',
    icon: DataAnalysis,
    load: async () => (await intelligenceApi.dashboards.list({ page: 1, size: 1 })).total,
  },
  {
    key: 'ai-kb',
    group: 'intelligence',
    label: '智能知识库',
    hint: '可访问的智能知识库',
    perm: 'ai:search:query',
    icon: Reading,
    load: async () => (await intelligenceApi.kb.list({ page: 1, size: 1 })).total,
  },
  {
    key: 'ai-agent',
    group: 'intelligence',
    label: '智能体执行',
    hint: '本人发起的智能体运行',
    perm: 'ai:agent:run',
    icon: Cpu,
    load: async () => (await intelligenceApi.agents.executions({ page: 1, size: 1 })).total,
  },
]

const auth = useAuthStore()
const loading = ref(false)
const error = ref('')
const counts = reactive<Record<string, StatValue>>({})
const gaps = ref<string[]>([])
const descriptionColumns = ref(3)

// 只暴露当前账号有权访问的模块；未授权模块不进入 DOM，也不会发起请求。
const visibleModules = computed(() => modules.filter((item) => auth.can(item.perm)))
const visibleGroups = computed(() =>
  groups
    .map((group) => ({
      ...group,
      modules: visibleModules.value.filter((item) => item.group === group.key),
    }))
    .filter((group) => group.modules.length > 0),
)
const summaryText = computed(
  () => `覆盖 ${visibleGroups.value.length} 个业务域、${visibleModules.value.length} 个模块`,
)

function syncDescriptionColumns() {
  descriptionColumns.value = window.innerWidth <= 720 ? 1 : window.innerWidth <= 1100 ? 2 : 3
}

async function load() {
  loading.value = true
  error.value = ''
  gaps.value = []

  // 页面初始化时确保已拉取当前用户权限列表（路由守卫已加载时直接复用）。
  if (!auth.user) {
    try {
      await auth.loadUserInfo()
    } catch (err) {
      loading.value = false
      error.value = `权限加载失败：${describeError(err)}`
      return
    }
  }

  const targets = visibleModules.value
  if (!targets.length) {
    loading.value = false
    return
  }

  // 每个模块独立请求：单域失败只降级对应卡片，不影响其他域。
  const results = await Promise.allSettled(targets.map((item) => item.load()))
  const failures: string[] = []
  results.forEach((result, index) => {
    const target = targets[index]
    if (result.status === 'fulfilled') {
      counts[target.key] = result.value
    } else {
      counts[target.key] = '-'
      failures.push(`${target.label}：${describeError(result.reason)}`)
    }
  })
  if (failures.length) error.value = failures.join('；')
  gaps.value = failures
  loading.value = false
}

onMounted(() => {
  syncDescriptionColumns()
  window.addEventListener('resize', syncDescriptionColumns)
  load()
})
onBeforeUnmount(() => window.removeEventListener('resize', syncDescriptionColumns))
</script>

<template>
  <div>
    <el-alert
      v-if="error"
      type="warning"
      :closable="false"
      show-icon
      title="部分模块加载失败（按域独立降级，其余模块不受影响；后端真实返回，未使用占位数据）"
      style="margin-bottom: 16px"
    >
      <div v-for="(item, i) in gaps" :key="i">{{ item }}</div>
    </el-alert>

    <header class="workbench-head">
      <div class="workbench-head__main">
        <h1>你好，{{ auth.displayName }}</h1>
        <p v-if="visibleModules.length">
          这里汇总你可访问的全部工作内容：{{ summaryText }}。数据来自平台与各业务域实时接口，未授权模块不展示、不请求。
        </p>
        <p v-else>当前账号暂无可汇总的工作模块。</p>
      </div>
      <el-button :loading="loading" @click="load">刷新数据</el-button>
    </header>

    <section v-for="group in visibleGroups" :key="group.key" class="domain-section">
      <div class="section-title">
        <span class="section-title__bar" />
        <h2>{{ group.label }}</h2>
        <span class="section-title__count">{{ group.modules.length }} 个模块</span>
      </div>
      <div class="module-grid">
        <PortalStatCard
          v-for="item in group.modules"
          :key="item.key"
          :data-module="item.key"
          :label="item.label"
          :value="counts[item.key] ?? '-'"
          :hint="item.hint"
          :icon="item.icon"
          :tone="item.tone"
          :loading="loading"
        />
      </div>
    </section>

    <section class="context-card">
      <div class="section-title">
        <span class="section-title__bar" />
        <h2>当前登录上下文</h2>
      </div>
      <el-descriptions :column="descriptionColumns" border size="small">
        <el-descriptions-item label="账号">{{ auth.user?.username || '-' }}</el-descriptions-item>
        <el-descriptions-item label="姓名">{{ auth.user?.real_name || auth.user?.name || '-' }}</el-descriptions-item>
        <el-descriptions-item label="用户 ID">{{ auth.userId ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="租户">{{ auth.user?.tenant_code || auth.user?.tenant_id || '-' }}</el-descriptions-item>
        <el-descriptions-item label="角色">{{ (auth.user?.roles || []).join('，') || '-' }}</el-descriptions-item>
        <el-descriptions-item label="权限数">{{ auth.permissions.length }}</el-descriptions-item>
      </el-descriptions>
    </section>
  </div>
</template>

<style scoped>
.workbench-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 20px;
}
.workbench-head h1 {
  margin: 0 0 6px;
  color: var(--fl-color-heading);
  font-size: 24px;
  font-weight: 600;
  line-height: 1.3;
  letter-spacing: 0.01em;
}
.workbench-head p {
  max-width: 760px;
  margin: 0;
  color: var(--fl-color-text-secondary);
  font-size: 14px;
  line-height: 1.65;
}
.domain-section {
  margin-bottom: 22px;
}
.section-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}
.section-title__bar {
  width: 3px;
  height: 15px;
  border-radius: 999px;
  background: var(--fl-color-primary);
}
.section-title h2 {
  margin: 0;
  color: var(--fl-color-text-primary);
  font-size: 16px;
  font-weight: 600;
}
.section-title__count {
  margin-left: auto;
  color: var(--fl-color-text-tertiary);
  font-size: 12px;
}
.module-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(196px, 1fr));
  gap: 14px;
}
.context-card {
  padding: 20px;
  background: #fff;
  border: 1px solid var(--fl-color-border);
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05);
}
@media (max-width: 640px) {
  .workbench-head {
    flex-direction: column;
    gap: 12px;
  }
  .workbench-head h1 {
    font-size: 22px;
  }
  .module-grid {
    grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
    gap: 12px;
  }
  .context-card {
    padding: 16px;
  }
}
@media (max-width: 460px) {
  .module-grid {
    grid-template-columns: 1fr;
  }
}
</style>
