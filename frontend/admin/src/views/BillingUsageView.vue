<script setup>
import { computed, ref, watch } from 'vue'
import { api } from '../api'
import { session } from '../store'
import AdminShell from '../components/AdminShell.vue'
import TenantBar from '../components/TenantBar.vue'
import { useTenantSelection } from '../billing/useTenantSelection'
import { METER_META, meterLabel } from '../billing/labels'
import { formatDate, formatPercent, formatQuantity } from '../billing/format'

const { tenantId, loading: tenantLoading, loadTenants } = useTenantSelection()

const usage = ref([])
const subscription = ref(null)
const loading = ref(false)
const error = ref('')

const order = Object.keys(METER_META)

const rows = computed(() =>
  [...usage.value].sort((a, b) => order.indexOf(a.meterCode) - order.indexOf(b.meterCode))
)

const seats = computed(() => rows.value.find(row => row.meterCode === 'seat_active'))
const units = computed(() => rows.value.find(row => row.meterCode === 'unit_subscribed'))
const overageRows = computed(() => rows.value.filter(row => Number(row.overageQty) > 0))
const periodStart = computed(() => rows.value[0]?.periodStart)

function normalizeError(e) {
  const details = e.details ? `（${JSON.stringify(e.details)}）` : ''
  return `${e.code ? `[${e.code}] ` : ''}${e.message}${details}`
}

async function loadUsage() {
  if (!tenantId.value) {
    return
  }
  loading.value = true
  error.value = ''
  try {
    const data = await api.billingUsage(session.token, tenantId.value, { size: 50 })
    usage.value = data?.items || data || []
  } catch (e) {
    usage.value = []
    error.value = normalizeError(e)
  }
  try {
    subscription.value = await api.billingSubscription(session.token, tenantId.value)
  } catch {
    subscription.value = null
  } finally {
    loading.value = false
  }
}

async function refreshAll() {
  await loadTenants()
  await loadUsage()
}

watch(
  tenantId,
  value => {
    if (value) {
      loadUsage()
    }
  },
  { immediate: true }
)
</script>

<template>
  <AdminShell
    active="usage"
    title="用量与配额"
    subtitle="席位与单元本期做实（HARD），API/存储/事件推送本期只采集展示不阻断。数据来自 /api/admin/billing/tenants/{tenantId}/usage。"
  >
    <template #actions>
      <button class="btn" type="button" :disabled="loading" @click="refreshAll">
        {{ loading ? '加载中…' : '刷新用量' }}
      </button>
    </template>

    <TenantBar v-model="tenantId" :loading="tenantLoading || loading" @refresh="refreshAll" />

    <div v-if="error" class="alert danger">
      <span>{{ error }}</span>
      <button class="btn small" type="button" @click="error = ''">关闭</button>
    </div>

    <section class="card muted" v-if="loading">正在加载用量聚合…</section>

    <template v-else>
      <div class="stats billing-stats">
        <div class="stat">
          <span class="muted">活跃席位</span>
          <div class="num">{{ formatQuantity(seats?.quantity) }}</div>
          <p class="muted">账期内峰值 MAX · 含 {{ formatQuantity(seats?.includedQty) }}</p>
          <div class="progress"><i :style="{ width: `${formatPercent(seats?.quantity, seats?.includedQty)}%` }" /></div>
        </div>
        <div class="stat">
          <span class="muted">已订阅单元</span>
          <div class="num">{{ formatQuantity(units?.quantity) }}</div>
          <p class="muted">硬限制 HARD · 含 {{ formatQuantity(units?.includedQty) }}</p>
          <div class="progress"><i :style="{ width: `${formatPercent(units?.quantity, units?.includedQty)}%` }" /></div>
        </div>
        <div class="stat">
          <span class="muted">超额计量项</span>
          <div class="num">{{ overageRows.length }}</div>
          <p class="muted">本期按 0 计价，账单标注 usageIncomplete</p>
        </div>
        <div class="stat">
          <span class="muted">账期</span>
          <div class="num" style="font-size: 18px;">{{ periodStart ? formatDate(periodStart) : '—' }}</div>
          <p class="muted">{{ subscription ? `订阅 ${subscription.status} · ${subscription.planCode}` : '未获取订阅' }}</p>
        </div>
      </div>

      <section class="card">
        <div class="section-head-row">
          <div>
            <h2>计量聚合（usage_rollup）</h2>
            <p class="muted">dedup_key 由采集方生成并可重放；重复上报不重复计量。</p>
          </div>
          <span class="pill">{{ rows.length }} 项</span>
        </div>
        <table>
          <thead>
            <tr>
              <th>计量项</th>
              <th>用量</th>
              <th>包含量</th>
              <th>超额</th>
              <th>使用率</th>
              <th>执行策略</th>
              <th>本期</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.meterCode">
              <td>
                <strong>{{ meterLabel(row.meterCode) }}</strong>
                <div class="muted mono">{{ row.meterCode }}</div>
              </td>
              <td>{{ formatQuantity(row.quantity) }}</td>
              <td>{{ formatQuantity(row.includedQty) }}</td>
              <td>
                <span :class="{ 'text-danger': Number(row.overageQty) > 0 }">
                  {{ formatQuantity(row.overageQty) }}
                </span>
              </td>
              <td style="min-width: 120px;">
                <div class="progress">
                  <i :style="{ width: `${formatPercent(row.quantity, row.includedQty)}%` }" />
                </div>
                <span class="muted">{{ formatPercent(row.quantity, row.includedQty) }}%</span>
              </td>
              <td>
                <span class="pill" :class="METER_META[row.meterCode]?.enforcement === 'HARD' ? 'tone-danger' : 'tone-gray'">
                  {{ METER_META[row.meterCode]?.enforcement || '—' }}
                </span>
              </td>
              <td>
                <span class="pill" :class="METER_META[row.meterCode]?.live ? 'tone-ok' : 'tone-gray'">
                  {{ METER_META[row.meterCode]?.live ? '做实' : '留桩' }}
                </span>
              </td>
              <td>{{ row.status }}</td>
            </tr>
            <tr v-if="!rows.length">
              <td colspan="8" class="muted empty-cell">该租户暂无用量聚合</td>
            </tr>
          </tbody>
        </table>
      </section>

      <section class="card">
        <h2 style="font-size: 16px;">席位口径（合同与前端提示一致）</h2>
        <ul class="rule-list">
          <li>统计 <code>app_user.status='ACTIVE'</code> 且存在该租户 <code>tenant_membership</code> 的账号。</li>
          <li>同一用户属于多个租户时，在每个租户各占 1 个席位。</li>
          <li>平台三员（PLATFORM_ADMIN / SYSTEM_ADMIN / SECURITY_ADMIN / SECURITY_AUDITOR）不计入租户席位。</li>
          <li>离职停用（DISABLED）不占席位；重新启用会重新占用。</li>
          <li>员工自助账号（EMPLOYEE）计入；服务账号（无 tenant_membership）不计入。</li>
        </ul>
      </section>
    </template>
  </AdminShell>
</template>
