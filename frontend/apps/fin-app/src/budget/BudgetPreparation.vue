<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { budgetVersionActionState } from './actions'
import {
  BUDGET_PERMISSIONS,
  budgetVersionStatusMeta,
  percentText
} from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['changed'])

const versions = ref([])
const selectedId = ref('')
const detail = ref(null)
const editable = ref([])
const loading = ref(true)
const detailLoading = ref(false)
const error = ref('')
const detailError = ref('')
const saving = ref(false)
const submitting = ref(false)
const toast = ref('')
const dirty = ref(false)
let toastTimer = null

const version = computed(() => detail.value?.version || null)
const checks = computed(() => detail.value?.checks || [])
const blocks = computed(() => checks.value.filter(item => item.level === 'BLOCK'))

function can(permission) {
  if (permission === BUDGET_PERMISSIONS.WRITE) {
    return props.canWrite
  }
  if (permission === BUDGET_PERMISSIONS.APPROVE) {
    return false
  }
  return false
}

const actions = computed(() => budgetVersionActionState(version.value, {
  can,
  userName: props.userName,
  checks: checks.value
}))

const editableTotals = computed(() => {
  const budget = editable.value.reduce((sum, line) => sum + (Number(line.budget) || 0), 0)
  const occupied = detail.value?.totals?.occupied || 0
  const actual = detail.value?.totals?.actual || 0
  const used = occupied + actual
  return {
    budget,
    occupied,
    actual,
    used,
    available: budget - used,
    rate: budget > 0 ? used / budget : 0
  }
})

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 4000)
}

async function loadVersions() {
  loading.value = true
  error.value = ''
  try {
    const data = await props.client.budgetVersions()
    versions.value = data?.items || []
    const preferred = versions.value.find(item => item.status === 'DRAFT')
      || versions.value.find(item => item.status === 'REJECTED')
      || versions.value[0]
    selectedId.value = preferred?.id || ''
    if (selectedId.value) {
      await loadDetail(selectedId.value)
    }
  } catch (e) {
    error.value = e.message || '预算版本加载失败'
  } finally {
    loading.value = false
  }
}

async function loadDetail(id) {
  detailLoading.value = true
  detailError.value = ''
  try {
    const data = await props.client.budgetVersion(id)
    detail.value = data
    editable.value = (data?.lines || []).map(line => ({
      ...line,
      budget: Number(line.budget) || 0
    }))
    dirty.value = false
  } catch (e) {
    detail.value = null
    editable.value = []
    detailError.value = e.message || '预算版本详情加载失败'
  } finally {
    detailLoading.value = false
  }
}

function onVersionChange(id) {
  selectedId.value = id
  loadDetail(id)
}

function onBudgetInput(line, value) {
  const amount = Number(value)
  line.budget = Number.isFinite(amount) ? amount : 0
  dirty.value = true
}

function resetEdits() {
  if (detail.value?.lines) {
    editable.value = detail.value.lines.map(line => ({ ...line, budget: Number(line.budget) || 0 }))
    dirty.value = false
    showToast('已恢复为最近一次保存的编制数据')
  }
}

function buildPayload() {
  return {
    lines: editable.value.map(line => ({
      id: line.id,
      templateId: line.templateId,
      // 真实接口按契约回写科目与四维（PUT /budget/budgets）
      accountCode: line.accountCode,
      legalEntity: line.legalEntity,
      department: line.department,
      costCenter: line.costCenter,
      project: line.project,
      period: line.period,
      periodNo: line.periodNo || line.period,
      budget: Number(line.budget) || 0,
      memo: line.memo
    }))
  }
}

async function save() {
  if (!actions.value.edit.allowed) {
    showToast(actions.value.edit.reason)
    return false
  }
  saving.value = true
  try {
    await props.client.saveBudgetLines(selectedId.value, buildPayload())
    await loadDetail(selectedId.value)
    showToast('预算编制数据已保存')
    emit('changed', '')
    return true
  } catch (e) {
    showToast(e.message || '预算保存失败')
    return false
  } finally {
    saving.value = false
  }
}

async function submit() {
  if (!actions.value.submit.allowed) {
    showToast(actions.value.submit.reason)
    return
  }
  submitting.value = true
  try {
    if (dirty.value) {
      await props.client.saveBudgetLines(selectedId.value, buildPayload())
    }
    await props.client.submitBudgetVersion(selectedId.value)
    await loadDetail(selectedId.value)
    const data = await props.client.budgetVersions()
    versions.value = data?.items || []
    showToast(`版本 ${version.value?.no || ''} 已提交审批`)
    emit('changed', '')
  } catch (e) {
    showToast(e.message || '预算提交失败')
  } finally {
    submitting.value = false
  }
}

onMounted(loadVersions)
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>预算版本</span>
          <select :value="selectedId" aria-label="选择预算版本" @change="onVersionChange($event.target.value)">
            <option v-for="item in versions" :key="item.id" :value="item.id">
              {{ item.modelName }} · {{ item.no }} {{ item.name }}（{{ budgetVersionStatusMeta(item.status).label }}）
            </option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn" type="button" :disabled="!actions.edit.allowed || saving || detailLoading || !detail" :title="actions.edit.reason" @click="save">
            {{ saving ? '保存中…' : '保存编制' }}
          </button>
          <button class="fin-btn primary" type="button" :disabled="!actions.submit.allowed || submitting || detailLoading || !detail" :title="actions.submit.reason" @click="submit">
            {{ submitting ? '提交中…' : '提交审批' }}
          </button>
          <button class="fin-btn" type="button" :disabled="!dirty" @click="resetEdits">撤销修改</button>
        </div>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">预算编制已禁用：缺少 <code>fin:budget:write</code> 权限。</p>
      <p v-else-if="!actions.edit.allowed" class="fin-perm-hint">{{ actions.edit.reason }}，仅编制中或已驳回版本可修改。</p>
      <p v-else-if="blocks.length" class="fin-perm-hint fin-danger-text">
        提交已禁用：预算检查存在 {{ blocks.length }} 项阻断，请先调整预算金额。
      </p>
    </section>

    <StatusState v-if="loading || detailLoading" state="loading" title="正在加载预算版本…" />
    <StatusState v-else-if="error || detailError" state="error" title="预算版本加载失败" :description="error || detailError" @retry="loadVersions" />
    <StatusState
      v-else-if="!detail"
      state="empty"
      title="暂无可编制的预算版本"
      description="请选择其他预算模型，或联系财务管理员创建预算版本。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>编制预算总额</span>
          <b class="fin-num">{{ money(editableTotals.budget) }}</b>
          <em>{{ editable.length }} 条明细 · {{ version.modelName }}</em>
        </div>
        <div class="fin-kpi">
          <span>已占用</span>
          <b class="fin-num">{{ money(editableTotals.occupied) }}</b>
          <em>已提交未实际发生</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>实际执行</span>
          <b class="fin-num">{{ money(editableTotals.actual) }}</b>
          <em>执行率 {{ percentText(editableTotals.rate) }}</em>
        </div>
        <div class="fin-kpi" :class="editableTotals.available < 0 ? 'is-danger' : ''">
          <span>可用预算</span>
          <b class="fin-num">{{ money(editableTotals.available) }}</b>
          <em>{{ version.no }} · {{ budgetVersionStatusMeta(version.status).label }}</em>
        </div>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>按维度编制</h3>
            <p class="fin-muted">按部门 / 项目 / 期间维度维护预算金额，保存后占用与实际执行数由业务系统回写。</p>
          </div>
          <StatusBadge :label="budgetVersionStatusMeta(version.status).label" :tone="budgetVersionStatusMeta(version.status).tone" />
        </div>

        <div class="fin-table-wrap">
          <table class="fin-table fin-prepare-table">
            <thead>
              <tr>
                <th>科目</th>
                <th>部门</th>
                <th>项目</th>
                <th>期间</th>
                <th class="right">预算金额</th>
                <th class="right">占用</th>
                <th class="right">实际</th>
                <th class="right">可用</th>
                <th class="right">执行率</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in editable" :key="line.id">
                <td>
                  <span class="fin-cell-main">{{ line.accountName }}</span>
                  <span class="fin-cell-sub fin-muted">{{ line.accountCode }}</span>
                </td>
                <td>{{ line.department }}</td>
                <td>
                  <span class="fin-cell-main">{{ line.project }}</span>
                  <span v-if="line.memo" class="fin-cell-sub fin-muted">{{ line.memo }}</span>
                </td>
                <td>{{ line.period }}</td>
                <td class="right">
                  <input
                    class="fin-cell-input fin-num"
                    type="number"
                    min="0"
                    step="0.01"
                    :value="line.budget"
                    :disabled="!actions.edit.allowed"
                    :title="actions.edit.allowed ? '' : actions.edit.reason"
                    :aria-label="`${line.accountName} 预算金额`"
                    @input="onBudgetInput(line, $event.target.value)"
                  />
                </td>
                <td class="right fin-num">{{ money(line.occupied) }}</td>
                <td class="right fin-num">{{ money(line.actual) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': line.budget - line.occupied - line.actual < 0 }">
                  {{ money(line.budget - line.occupied - line.actual) }}
                </td>
                <td class="right fin-num">{{ percentText(line.rate) }}</td>
              </tr>
            </tbody>
            <tfoot>
              <tr>
                <td colspan="4" class="fin-total-label">合计</td>
                <td class="right fin-num">{{ money(editableTotals.budget) }}</td>
                <td class="right fin-num">{{ money(editableTotals.occupied) }}</td>
                <td class="right fin-num">{{ money(editableTotals.actual) }}</td>
                <td class="right fin-num">{{ money(editableTotals.available) }}</td>
                <td class="right fin-num">{{ percentText(editableTotals.rate) }}</td>
              </tr>
            </tfoot>
          </table>
        </div>
        <p v-if="dirty" class="fin-perm-hint">存在未保存修改，提交审批前会自动保存。</p>
      </section>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
