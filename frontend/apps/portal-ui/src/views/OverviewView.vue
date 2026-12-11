<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, type Component } from 'vue'
import { Aim, AlarmClock, Document, Tickets, TrendCharts, UserFilled } from '@element-plus/icons-vue'
import { crmApi } from '@fenglin/api-client'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'
import PortalStatCard from '@/components/PortalStatCard.vue'

type ModuleKey = 'leads' | 'customers' | 'opportunities' | 'quotations' | 'contracts' | 'reminders'

interface WorkbenchModule {
  key: ModuleKey
  label: string
  hint: string
  perm: string
  icon: Component
  tone?: 'warning'
  load: () => Promise<number>
}

// 每个统计模块绑定后端真实权限码：未授权时不渲染、不请求，避免越权与信息泄露。
const modules: WorkbenchModule[] = [
  {
    key: 'leads',
    label: '我的线索',
    hint: '待跟进与已分配',
    perm: 'crm:lead:self:view',
    icon: Aim,
    load: async () => (await crmApi.leads.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'customers',
    label: '我的客户',
    hint: '负责人为当前账号',
    perm: 'crm:customer:self:view',
    icon: UserFilled,
    load: async () => (await crmApi.customers.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'opportunities',
    label: '我的商机',
    hint: '进行中与已赢单',
    perm: 'crm:opportunity:self:view',
    icon: TrendCharts,
    load: async () => (await crmApi.opportunities.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'quotations',
    label: '我的报价',
    hint: '含审批中',
    perm: 'crm:quotation:self:view',
    icon: Tickets,
    load: async () => (await crmApi.quotations.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'contracts',
    label: '我的合同',
    hint: '按合同负责人过滤',
    perm: 'crm:contract:self:view',
    icon: Document,
    load: async () => (await crmApi.contracts.my({ page: 1, size: 1 })).total,
  },
  {
    key: 'reminders',
    label: '回款提醒',
    hint: '近 30 天到期或已逾期',
    perm: 'crm:payment:self:view',
    icon: AlarmClock,
    tone: 'warning',
    load: async () => (await crmApi.payments.myReminders({ upcoming_days: 30, page: 1, size: 1 })).total,
  },
]

const auth = useAuthStore()
const loading = ref(false)
const error = ref('')
const counts = reactive<Record<ModuleKey, number | string>>({
  leads: '-',
  customers: '-',
  opportunities: '-',
  quotations: '-',
  contracts: '-',
  reminders: '-',
})
const gaps = ref<string[]>([])
const descriptionColumns = ref(3)

// 只暴露当前账号有权访问的模块，模板不做 v-show/占位，未授权模块不会进入 DOM。
const visibleModules = computed(() => modules.filter((item) => auth.can(item.perm)))
const moduleSummary = computed(() => visibleModules.value.map((item) => item.label).join('、'))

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
      title="部分统计加载失败（后端真实返回，未使用占位数据）"
      style="margin-bottom: 16px"
    >
      <div v-for="(item, i) in gaps" :key="i">{{ item }}</div>
    </el-alert>

    <header class="workbench-head">
      <div class="workbench-head__main">
        <h1>你好，{{ auth.displayName }}</h1>
        <p v-if="visibleModules.length">
          这里汇总你可访问的业务模块：{{ moduleSummary }}，数据全部来自 CRM 服务实时接口。
        </p>
        <p v-else>当前账号暂无可汇总的业务数据。</p>
      </div>
      <el-button :loading="loading" @click="load">刷新数据</el-button>
    </header>

    <div v-if="visibleModules.length" class="stat-grid">
      <PortalStatCard
        v-for="item in visibleModules"
        :key="item.key"
        :label="item.label"
        :value="counts[item.key]"
        :hint="item.hint"
        :icon="item.icon"
        :tone="item.tone"
        :loading="loading"
      />
    </div>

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
.stat-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}
.context-card {
  padding: 20px;
  background: #fff;
  border: 1px solid var(--fl-color-border);
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05);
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
@media (max-width: 1080px) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 640px) {
  .workbench-head {
    flex-direction: column;
    gap: 12px;
  }
  .workbench-head h1 {
    font-size: 22px;
  }
  .stat-grid {
    grid-template-columns: 1fr;
  }
  .context-card {
    padding: 16px;
  }
}
</style>
