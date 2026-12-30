<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../api'
import { session } from '../store'
import AdminShell from '../components/AdminShell.vue'
import StatusPill from '../components/StatusPill.vue'
import { formatDateTime } from '../billing/format'

const loading = ref(false)
const error = ref('')
const notice = ref('')
const saving = ref(false)
const queue = ref([])
const selected = ref(null)

const stats = computed(() => ({
  total: queue.value.length,
  provisioning: queue.value.filter(item => item.provisioning?.status === 'PROVISIONING').length,
  failed: queue.value.filter(item => item.provisioning?.status === 'PROVISION_FAILED').length,
  done: queue.value.filter(item => ['PROVISIONED', 'SUCCEEDED'].includes(item.provisioning?.status)).length
}))

function normalizeError(e) {
  const details = e.details ? `（${JSON.stringify(e.details)}）` : ''
  return `${e.code ? `[${e.code}] ` : ''}${e.message}${details}`
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const tenants = (await api.tenants(session.token)) || []
    const records = await Promise.all(
      tenants.map(async tenant => {
        try {
          const provisioning = await api.provisioning(session.token, tenant.tenantId)
          return { tenant, provisioning }
        } catch (e) {
          return { tenant, provisioning: null, provisioningError: e.code || e.message }
        }
      })
    )
    queue.value = records.sort((a, b) => {
      const weight = value => (value === 'PROVISION_FAILED' ? 0 : value === 'PROVISIONING' ? 1 : 2)
      return weight(a.provisioning?.status) - weight(b.provisioning?.status)
    })
    if (!selected.value && queue.value.length) {
      selected.value = queue.value.find(item => item.provisioning?.status === 'PROVISION_FAILED')?.tenant.tenantId
        || queue.value[0].tenant.tenantId
    }
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    loading.value = false
  }
}

function select(tenantId) {
  selected.value = tenantId
}

const selectedRecord = computed(
  () => queue.value.find(item => item.tenant.tenantId === selected.value) || null
)

async function retry(item) {
  if (!window.confirm(`确认重试租户 ${item.tenant.tenantName} 的开通编排？仅失败实例可重试。`)) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    await api.retryProvisioning(session.token, item.tenant.tenantId)
    notice.value = `已重新提交 ${item.tenant.tenantName} 的开通编排，当前步骤将重新执行`
    await load()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <AdminShell
    active="provisioning"
    title="开通审批队列"
    subtitle="审批通过后由 tenant 调用 billing 创建订阅并进入开通编排（设计文档 02 §7.1）。本页展示编排状态、步骤日志与失败重试；04 未定义独立审批接口，审批动作不在前端伪造。"
  >
    <template #actions>
      <button class="btn" type="button" :disabled="loading" @click="load">
        {{ loading ? '加载中…' : '刷新队列' }}
      </button>
    </template>

    <div v-if="error" class="alert danger">
      <span>{{ error }}</span>
      <button class="btn small" type="button" @click="error = ''">关闭</button>
    </div>
    <div v-if="notice" class="alert ok">{{ notice }}</div>

    <div class="stats billing-stats">
      <div class="stat"><span class="muted">队列总数</span><div class="num">{{ stats.total }}</div></div>
      <div class="stat"><span class="muted">开通中</span><div class="num">{{ stats.provisioning }}</div></div>
      <div class="stat"><span class="muted">失败待重试</span><div class="num text-danger">{{ stats.failed }}</div></div>
      <div class="stat"><span class="muted">已完成</span><div class="num">{{ stats.done }}</div></div>
    </div>

    <section class="card">
      <div class="section-head-row">
        <div>
          <h2>开通队列</h2>
          <p class="muted">
            顺序：企业信息 → 套餐 → 套件 → 管理员 → 确认；订阅必选单元未覆盖时返回 422 FL110601。
          </p>
        </div>
      </div>
      <table>
        <thead>
          <tr>
            <th>租户</th>
            <th>套餐 / 席位</th>
            <th>租户状态</th>
            <th>编排状态</th>
            <th>当前步骤</th>
            <th>开始时间</th>
            <th>失败原因</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="item in queue"
            :key="item.tenant.tenantId"
            :class="{ 'row-active': item.tenant.tenantId === selected }"
          >
            <td>
              <strong>{{ item.tenant.tenantName }}</strong>
              <div class="muted mono">{{ item.tenant.tenantCode }} · {{ item.tenant.tenantId }}</div>
            </td>
            <td>{{ item.tenant.planCode }} / {{ item.tenant.seatQuota }}</td>
            <td><StatusPill :status="item.tenant.status" /></td>
            <td>
              <StatusPill v-if="item.provisioning" :status="item.provisioning.status" />
              <span v-else class="muted">无编排记录</span>
            </td>
            <td>{{ item.provisioning?.currentStep || '—' }}</td>
            <td>{{ item.provisioning?.startedAt ? formatDateTime(item.provisioning.startedAt) : '—' }}</td>
            <td class="muted cell-desc">{{ item.provisioning?.lastError || '—' }}</td>
            <td class="row-actions">
              <button class="btn small" type="button" @click="select(item.tenant.tenantId)">步骤</button>
              <button
                v-if="item.provisioning?.status === 'PROVISION_FAILED'"
                class="btn small"
                type="button"
                :disabled="saving"
                @click="retry(item)"
              >
                重试
              </button>
            </td>
          </tr>
          <tr v-if="!queue.length && !loading">
            <td colspan="8" class="muted empty-cell">暂无开通队列</td>
          </tr>
        </tbody>
      </table>
    </section>

    <section v-if="selectedRecord" class="card">
      <div class="section-head-row">
        <div>
          <h2>{{ selectedRecord.tenant.tenantName }} · 开通步骤</h2>
          <p class="muted">
            编排 ID {{ selectedRecord.provisioning?.provisioningId || '—' }} ·
            {{ selectedRecord.provisioning?.finishedAt ? `完成于 ${formatDateTime(selectedRecord.provisioning.finishedAt)}` : '进行中' }}
          </p>
        </div>
        <StatusPill v-if="selectedRecord.provisioning" :status="selectedRecord.provisioning.status" />
      </div>

      <div v-if="!selectedRecord.provisioning" class="muted">
        该租户无开通编排记录（{{ selectedRecord.provisioningError }}）。
      </div>
      <template v-else>
        <p v-if="selectedRecord.provisioning.lastError" class="alert danger">
          {{ selectedRecord.provisioning.lastError }}
        </p>
        <ol class="step-list">
          <li
            v-for="step in selectedRecord.provisioning.steps"
            :key="step.stepCode"
            :class="`step-${step.status.toLowerCase()}`"
          >
            <div class="step-marker">{{ step.status === 'DONE' ? '✓' : step.status === 'FAILED' ? '!' : step.status === 'RUNNING' ? '…' : '·' }}</div>
            <div class="step-body">
              <div class="step-title">
                <strong>{{ step.stepCode }}</strong>
                <StatusPill :status="step.status" />
                <span class="muted">尝试 {{ step.attempts }} 次</span>
              </div>
              <div class="muted">
                开始 {{ step.startedAt ? formatDateTime(step.startedAt) : '—' }} ·
                结束 {{ step.finishedAt ? formatDateTime(step.finishedAt) : '—' }}
              </div>
              <div v-if="step.error" class="text-danger">{{ step.error }}</div>
            </div>
          </li>
        </ol>
        <p class="muted" style="font-size: 12px;">
          步骤状态：PENDING / RUNNING / DONE / FAILED / SKIPPED；重试仅允许
          <code>PROVISION_FAILED</code>，其他状态返回 409 FL110203。
        </p>
      </template>
    </section>
  </AdminShell>
</template>
