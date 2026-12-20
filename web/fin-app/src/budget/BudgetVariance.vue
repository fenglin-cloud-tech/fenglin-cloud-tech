<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { budgetVersionStatusMeta, percentText } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const versions = ref([])
const selectedId = ref('')
const detail = ref(null)
const loading = ref(true)
const detailLoading = ref(false)
const error = ref('')
const detailError = ref('')
const execOpen = ref(false)
const execForm = ref({ itemId: '', executionType: 'COMMITTED', amount: 0, periodNo: '', businessNo: '', description: '' })
const execSaving = ref(false)
const execError = ref('')
const toast = ref('')
let toastTimer = null

const version = computed(() => detail.value?.version || null)
const totals = computed(() => detail.value?.totals || {})
const variance = computed(() => detail.value?.variance || {})
const dimensions = computed(() => variance.value.byDimension || [])
const alerts = computed(() => variance.value.alerts || [])
const lines = computed(() => detail.value?.lines || [])
const timeline = computed(() => detail.value?.timeline || [])

async function loadVersions() {
  loading.value = true
  error.value = ''
  try {
    const data = await props.client.budgetVersions()
    versions.value = data?.items || []
    const preferred = versions.value.find(item => item.isCurrent)
      || versions.value.find(item => item.status === 'SUBMITTED')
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
    detail.value = await props.client.budgetVersion(id)
  } catch (e) {
    detail.value = null
    detailError.value = e.message || '差异分析加载失败'
  } finally {
    detailLoading.value = false
  }
}

function onVersionChange(id) {
  selectedId.value = id
  loadDetail(id)
}

function barWidth(value, max) {
  return `${Math.min(100, Math.max(2, ((Number(value) || 0) / (max || 1)) * 100))}%`
}

const canRecordExecution = computed(() =>
  props.canWrite && props.client?.mock === false && ['APPROVED', 'LOCKED'].includes(version.value?.status || ''))

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

function openExecution() {
  const first = lines.value[0]
  execForm.value = {
    itemId: first?.id || '',
    executionType: 'COMMITTED',
    amount: 0,
    periodNo: first?.period || '',
    businessType: 'EXPENSE',
    businessNo: '',
    description: ''
  }
  execError.value = ''
  execOpen.value = true
}

function onLineChange(itemId) {
  const line = lines.value.find(item => item.id === itemId)
  execForm.value.periodNo = line?.period || execForm.value.periodNo
}

async function submitExecution() {
  if (!execForm.value.itemId) {
    execError.value = '请选择预算明细'
    return
  }
  if (!(Number(execForm.value.amount) > 0)) {
    execError.value = '执行金额必须大于 0'
    return
  }
  execSaving.value = true
  execError.value = ''
  try {
    await props.client.recordBudgetExecution(selectedId.value, {
      itemId: execForm.value.itemId,
      executionType: execForm.value.executionType,
      amount: Number(execForm.value.amount),
      periodNo: execForm.value.periodNo || null,
      businessType: execForm.value.businessType || null,
      businessNo: execForm.value.businessNo || null,
      description: execForm.value.description || null
    })
    execOpen.value = false
    showToast(`${execForm.value.executionType === 'COMMITTED' ? '占用' : '实际'}执行数已登记`)
    await loadDetail(selectedId.value)
  } catch (e) {
    execError.value = e.message || '执行数登记失败'
  } finally {
    execSaving.value = false
  }
}

onMounted(loadVersions)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>预算版本</span>
          <select :value="selectedId" aria-label="选择差异分析版本" @change="onVersionChange($event.target.value)">
            <option v-for="item in versions" :key="item.id" :value="item.id">
              {{ item.modelName }} · {{ item.no }} {{ item.name }}（{{ budgetVersionStatusMeta(item.status).label }}）
            </option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button v-if="canRecordExecution" class="fin-btn" type="button" @click="openExecution">登记执行数</button>
          <span class="fin-badge tone-info">执行差异 = 可用预算 + 超支预警</span>
        </div>
      </div>
    </section>

    <StatusState v-if="loading || detailLoading" state="loading" title="正在计算预算差异…" />
    <StatusState v-else-if="error || detailError" state="error" title="预算差异加载失败" :description="error || detailError" @retry="loadVersions" />
    <StatusState
      v-else-if="!detail"
      state="empty"
      title="暂无预算差异数据"
      description="请选择其他预算版本，或先在「按维度编制」中维护预算。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>预算总额</span>
          <b class="fin-num">{{ money(totals.budget) }}</b>
          <em>{{ version.modelName }} · {{ version.no }}</em>
        </div>
        <div class="fin-kpi">
          <span>占用 + 实际</span>
          <b class="fin-num">{{ money(totals.used) }}</b>
          <em>占用 {{ money(totals.occupied) }} · 实际 {{ money(totals.actual) }}</em>
        </div>
        <div class="fin-kpi" :class="totals.available < 0 ? 'is-danger' : 'is-ok'">
          <span>可用预算</span>
          <b class="fin-num">{{ money(totals.available) }}</b>
          <em>{{ totals.available < 0 ? '已超预算，需追加或压缩支出' : '剩余可用额度' }}</em>
        </div>
        <div class="fin-kpi" :class="variance.summary?.alertCount ? 'is-warn' : 'is-ok'">
          <span>差异预警</span>
          <b class="fin-num">{{ variance.summary?.alertCount || 0 }}</b>
          <em>超预算 {{ variance.summary?.exceededCount || 0 }} · 接近上限 {{ variance.summary?.warningCount || 0 }}</em>
        </div>
      </section>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>部门维度差异</h3>
              <p class="fin-muted">按部门汇总预算、占用与实际执行，快速定位超支单元。</p>
            </div>
            <span class="fin-muted">执行率 {{ percentText(totals.rate) }}</span>
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>部门</th>
                  <th class="right">预算</th>
                  <th class="right">占用</th>
                  <th class="right">实际</th>
                  <th class="right">可用</th>
                  <th class="right">执行率</th>
                  <th>预警</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in dimensions" :key="item.key">
                  <td>
                    <span class="fin-cell-main">{{ item.label }}</span>
                    <span class="fin-cell-sub fin-muted">{{ item.lineCount }} 条预算</span>
                  </td>
                  <td class="right fin-num">{{ money(item.budget) }}</td>
                  <td class="right fin-num">{{ money(item.occupied) }}</td>
                  <td class="right fin-num">{{ money(item.actual) }}</td>
                  <td class="right fin-num" :class="{ 'fin-danger-text': item.available < 0 }">{{ money(item.available) }}</td>
                  <td class="right fin-num">{{ percentText(item.rate) }}</td>
                  <td>
                    <StatusBadge :label="item.alert.label" :tone="item.alert.tone" />
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="fin-dimension-bars">
            <div v-for="item in dimensions" :key="`bar-${item.key}`" class="fin-dimension-bar">
              <span class="fin-muted">{{ item.label }}</span>
              <div class="fin-bar-track">
                <span class="fin-bar-fill" :class="`tone-${item.alert.tone}`" :style="{ width: barWidth(item.rate * 100, 100) }"></span>
              </div>
              <span class="fin-muted fin-num">{{ percentText(item.rate) }}</span>
            </div>
          </div>
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>差异预警</h3>
              <p class="fin-muted">执行率达到 90% 预警，超过 100% 判定超预算。</p>
            </div>
            <span class="fin-badge" :class="alerts.length ? 'tone-danger' : 'tone-ok'">{{ alerts.length }} 条</span>
          </div>
          <StatusState
            v-if="!alerts.length"
            state="empty"
            title="暂无差异预警"
            description="该版本所有预算条目执行率均低于 90%。"
          />
          <ul v-else class="fin-alert-list">
            <li v-for="alert in alerts" :key="alert.lineId">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ alert.title }}</span>
                <StatusBadge :label="alert.level === 'exceeded' ? '已超预算' : '接近上限'" :tone="alert.tone" />
              </div>
              <div class="fin-bar-track">
                <span class="fin-bar-fill" :class="`tone-${alert.tone}`" :style="{ width: `${Math.min(100, alert.rate * 100)}%` }"></span>
              </div>
              <div class="fin-aging-meta fin-muted">
                <span>{{ alert.project }}</span>
                <span>{{ percentText(alert.rate) }}</span>
              </div>
              <p class="fin-alert-note">{{ alert.detail }}</p>
            </li>
          </ul>
        </section>
      </div>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>条目级差异</h3>
            <p class="fin-muted">逐条对比预算、占用与实际，可用为负表示已超预算。</p>
          </div>
          <span class="fin-muted">{{ lines.length }} 条</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>科目 / 项目</th>
                <th>部门</th>
                <th>期间</th>
                <th class="right">预算</th>
                <th class="right">占用</th>
                <th class="right">实际</th>
                <th class="right">差异（可用）</th>
                <th class="right">执行率</th>
                <th>预警</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in lines" :key="line.id">
                <td>
                  <span class="fin-cell-main">{{ line.accountName }}</span>
                  <span class="fin-cell-sub fin-muted">{{ line.project }}</span>
                </td>
                <td>{{ line.department }}</td>
                <td>{{ line.period }}</td>
                <td class="right fin-num">{{ money(line.budget) }}</td>
                <td class="right fin-num">{{ money(line.occupied) }}</td>
                <td class="right fin-num">{{ money(line.actual) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': line.available < 0 }">{{ money(line.available) }}</td>
                <td class="right fin-num">{{ percentText(line.rate) }}</td>
                <td><StatusBadge :label="line.alert.label" :tone="line.alert.tone" /></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-if="timeline.length" class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>版本时间线</h3>
            <p class="fin-muted">记录编制、提交、审批、驳回与锁定的完整轨迹。</p>
          </div>
        </div>
        <ul class="fin-timeline">
          <li v-for="(item, index) in timeline" :key="`${item.at}-${index}`">
            <span class="fin-timeline-dot" :class="{ done: index < timeline.length - 1 }"></span>
            <div class="fin-timeline-title">{{ item.title }}</div>
            <div class="fin-timeline-who">{{ item.at }} · {{ item.by }}</div>
            <div class="fin-timeline-note fin-muted">{{ item.note }}</div>
          </li>
        </ul>
      </section>
    </template>

    <div v-if="execOpen" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="登记预算执行数">
        <div class="fin-modal-head">
          <div>
            <h3>登记执行数</h3>
            <p class="fin-modal-sub fin-muted">按预算项登记占用（COMMITTED）或实际（ACTUAL），累计执行触发预警阈值时自动生成预算预警。</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="execOpen = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field fin-field-wide">
              <span>预算明细</span>
              <select :value="execForm.itemId" @change="onLineChange($event.target.value)">
                <option v-for="line in lines" :key="line.id" :value="line.id">
                  {{ line.accountCode }} {{ line.accountName }} · {{ line.department }} · {{ line.period }}
                </option>
              </select>
            </label>
            <label class="fin-field">
              <span>执行类型</span>
              <select v-model="execForm.executionType">
                <option value="COMMITTED">占用（已提交未发生）</option>
                <option value="ACTUAL">实际（已发生）</option>
              </select>
            </label>
            <label class="fin-field">
              <span>执行金额</span>
              <input v-model.number="execForm.amount" type="number" min="0" step="0.01" />
            </label>
            <label class="fin-field">
              <span>期间</span>
              <input v-model="execForm.periodNo" type="text" placeholder="2026-12" />
            </label>
            <label class="fin-field">
              <span>业务单号</span>
              <input v-model="execForm.businessNo" type="text" placeholder="EXP202612010001" />
            </label>
            <label class="fin-field fin-field-wide">
              <span>说明</span>
              <input v-model="execForm.description" type="text" placeholder="执行数来源与口径" />
            </label>
          </div>
          <p v-if="execError" class="fin-form-error">{{ execError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="execOpen = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="execSaving" @click="submitExecution">
            {{ execSaving ? '登记中…' : '确认登记' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
