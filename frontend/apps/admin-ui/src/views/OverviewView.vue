<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { PageHeader, GapNotice, StatCard } from '@fenglin/ui-admin'
import { aiApi, auditApi, iamApi, lowcodeApi, messageApi, openApi, platformBillingApi, reportApi, tenantApi, workflowApi } from '@/api'
import { describeError } from '@/utils/error'
import { adminMenu } from '@/config/menu'
import { useAuthStore } from '@/stores/auth'

interface MetricCard {
  key: string
  label: string
  value: string
  hint: string
  tone: 'default' | 'success' | 'warning' | 'danger'
}

const auth = useAuthStore()
const loading = ref(false)
const cards = reactive<MetricCard[]>([
  { key: 'tenants', label: '租户总数', value: '—', hint: 'GET /admin/tenants', tone: 'default' },
  { key: 'packages', label: '套餐数量', value: '—', hint: 'GET /admin/packages', tone: 'default' },
  { key: 'users', label: '用户总数', value: '—', hint: 'GET /admin/users', tone: 'default' },
  { key: 'audits', label: '审计事件', value: '—', hint: 'GET /admin/audits', tone: 'default' },
  { key: 'unread', label: '未读消息', value: '—', hint: 'GET /messages', tone: 'warning' },
  { key: 'workflow', label: '运行中流程', value: '—', hint: 'GET /admin/workflow/monitor/stats', tone: 'default' },
  { key: 'lowcode', label: '低代码应用', value: '—', hint: 'GET /admin/lowcode/apps', tone: 'default' },
  { key: 'metrics', label: '指标定义', value: '—', hint: 'GET /admin/metrics', tone: 'default' },
  { key: 'aiCalls', label: 'AI 调用记录', value: '—', hint: 'GET /admin/ai/metering', tone: 'default' },
])

function find(key: string) {
  return cards.find((item) => item.key === key)!
}

function markFailed(key: string, error: unknown) {
  const card = find(key)
  card.value = '不可用'
  card.hint = describeError(error)
  card.tone = 'danger'
}

async function refresh() {
  loading.value = true
  const canPlatformTenants = auth.can('platform:tenant:switch')
  const canCallLogs = auth.can('platform:openapi:calllog:view')
  // 平台专属指标：无权限时直接跳过请求，避免制造 403
  if (!canPlatformTenants) {
    find('tenants').value = '—'
    find('tenants').hint = '仅平台可见'
    find('packages').value = '—'
    find('packages').hint = '仅平台可见'
  }
  if (!canCallLogs) {
    find('aiCalls').hint = '开放平台调用日志仅平台可见'
  }
  const jobs: Array<{ key: string; task: Promise<void> }> = [
    ...(canPlatformTenants
      ? [
          {
            key: 'tenants',
            task: tenantApi.list({ page: 1, size: 1 }).then((r) => {
              find('tenants').value = String(r.total)
            }),
          },
          {
            key: 'packages',
            task: platformBillingApi.packages().then((r) => {
              find('packages').value = String(r.length)
            }),
          },
        ]
      : []),
    {
      key: 'users',
      task: iamApi.listUsers({ page: 1, size: 1 }).then((r) => {
        find('users').value = String(r.total)
      }),
    },
    {
      key: 'audits',
      task: auditApi.list({ page: 1, size: 1 }).then((r) => {
        find('audits').value = String(r.total)
      }),
    },
    {
      key: 'unread',
      task: messageApi.list({ page: 1, size: 1 }).then((r) => {
        find('unread').value = String(r.unread_count ?? 0)
      }),
    },
    {
      key: 'workflow',
      task: workflowApi.stats().then((r) => {
        find('workflow').value = String(r.running)
        find('workflow').hint = `完成 ${r.completed} · 超时 ${r.timeout} · 平均 ${r.avg_duration_minutes.toFixed(1)} 分钟`
      }),
    },
    {
      key: 'lowcode',
      task: lowcodeApi.list({ page: 1, size: 1 }).then((r) => {
        find('lowcode').value = String(r.total)
      }),
    },
    {
      key: 'metrics',
      task: reportApi.listMetrics({ page: 1, size: 1 }).then((r) => {
        find('metrics').value = String(r.total)
      }),
    },
    {
      key: 'aiCalls',
      task: aiApi.metering({}).then((r) => {
        find('aiCalls').value = String(r.records?.length ?? 0)
      }),
    },
    ...(canCallLogs
      ? [{
          key: 'aiCallsLog',
          task: openApi.callLogs({ page: 1, size: 1 }).then((r) => {
            find('aiCalls').hint = `开放平台调用日志 ${r.total} 条`
          }),
        }]
      : []),
  ]
  const results = await Promise.allSettled(jobs.map((job) => job.task))
  results.forEach((result, index) => {
    if (result.status === 'rejected') {
      const key = jobs[index].key
      if (key !== 'aiCallsLog') markFailed(key, result.reason)
    }
  })
  loading.value = false
}

onMounted(refresh)
</script>

<template>
  <div>
    <PageHeader
      module="报表中心 · A-02"
      title="运营概览"
      description="按当前登录令牌租户聚合各中台真实接口数据；无权限或接口缺失的指标明确标记为不可用。"
    >
      <template #actions>
        <el-button :loading="loading" @click="refresh">刷新</el-button>
      </template>
    </PageHeader>

    <GapNotice
      :items="[
        '后端未提供统一运营概览聚合接口，本页通过租户、套餐、IAM、审计、消息、流程、低代码、报表、AI、开放平台等真实接口聚合。',
        '任一指标接口 403/404 时显示“不可用”，不使用模拟数据；账单与计量按租户维度在“订阅与账单”“计量与配额”页查看。',
        '当前账号权限码：' + (auth.permissions.length
          ? `共 ${auth.permissions.length} 项（如 ${auth.permissions.slice(0, 5).join('、')}${auth.permissions.length > 5 ? ' 等' : ''}）`
          : '空') + '。',
      ]"
    />

    <div class="fl-grid fl-grid--4 overview-cards">
      <StatCard
        v-for="card in cards"
        :key="card.key"
        :label="card.label"
        :value="card.value"
        :hint="card.hint"
        :tone="card.tone"
        :loading="loading"
      />
    </div>

    <div class="fl-card module-nav">
      <div class="fl-section-title">
        <span>13 个中台管理页面</span>
        <span class="fl-muted">按 UIUX 规范与 P3 范围收敛</span>
      </div>
      <div class="module-grid">
        <router-link v-for="item in adminMenu" :key="item.path" :to="item.path" class="module-card">
          <div class="module-card__head">
            <strong>{{ item.title }}</strong>
            <el-tag size="small" effect="plain">{{ item.module }}</el-tag>
          </div>
          <span class="fl-mono">{{ item.path }}</span>
          <span v-if="item.requiredPermission" class="module-card__perm">
            权限码：{{ item.requiredPermission }}
          </span>
        </router-link>
      </div>
    </div>
  </div>
</template>

<style scoped>
.overview-cards {
  margin-bottom: var(--fl-space-lg);
}
.module-nav {
  margin-bottom: var(--fl-space-lg);
}
.module-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}
.module-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 14px;
  border: 1px solid var(--fl-color-border);
  border-radius: var(--fl-radius-md);
  color: var(--fl-color-text-primary);
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}
.module-card:hover {
  border-color: var(--fl-color-primary);
  box-shadow: var(--fl-shadow-md);
}
.module-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.module-card__perm {
  font-size: 11px;
  color: var(--fl-color-text-secondary);
}
@media (max-width: 1100px) {
  .module-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 700px) {
  .module-grid {
    grid-template-columns: 1fr;
  }
}
</style>
