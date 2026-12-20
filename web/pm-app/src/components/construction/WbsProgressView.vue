<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import DrawerShell from '../DrawerShell.vue'
import ApprovalDialog from '../ApprovalDialog.vue'
import { PM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { percent, today } from '../../format'

const props = defineProps({
  project: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('pm')

const state = reactive({
  loading: true,
  error: '',
  reports: [],
  visual: [],
  wbsNodes: [],
  milestones: []
})
const period = ref(today().slice(0, 7))
const dialog = reactive({ type: '', error: '' })
const saving = ref(false)
const reportForm = reactive({
  wbsId: '',
  period: today().slice(0, 7),
  percent: 20,
  description: ''
})
const visualForm = reactive({
  period: today().slice(0, 7),
  milestoneId: '',
  nodeName: '',
  plannedPercent: 50,
  actualPercent: 0,
  description: ''
})
const approval = reactive({ open: false, row: null, error: '' })

const notes = computed(() => missingPermissionNotes(props.permissionSet, [PM_PERMISSIONS.TASK_WRITE]))

const latestByWbs = computed(() => {
  const map = new Map()
  state.reports.filter(item => item.status === 'APPROVED').forEach(item => {
    const current = map.get(item.wbsId)
    if (!current || `${item.period}` > `${current.period}`) {
      map.set(item.wbsId, item)
    }
  })
  return map
})

const summary = computed(() => {
  const approved = [...latestByWbs.value.values()]
  const wbs = approved.length
    ? approved.reduce((total, item) => total + Number(item.cumulativePercent || 0), 0) / approved.length
    : 0
  const confirmed = state.visual.filter(item => item.status === 'CONFIRMED')
  const visual = confirmed.length
    ? confirmed.reduce((total, item) => total + Number(item.actualPercent || 0), 0) / confirmed.length
    : 0
  const planned = confirmed.length
    ? confirmed.reduce((total, item) => total + Number(item.plannedPercent || 0), 0) / confirmed.length
    : 0
  return {
    wbs,
    visual,
    planned,
    variance: visual - planned,
    pending: state.reports.filter(item => item.status === 'SUBMITTED').length,
    visualDraft: state.visual.filter(item => item.status === 'DRAFT').length
  }
})

const wbsOptions = computed(() => state.wbsNodes
  .map(item => ({
    ...item,
    remaining: reportRemaining(item.id)
  }))
  .filter(item => item.remaining > 0.0001))

function reportRemaining(wbsId) {
  const used = state.reports
    .filter(item => item.wbsId === wbsId && item.status !== 'REJECTED')
    .reduce((total, item) => total + Number(item.reportedPercent || 0), 0)
  return Math.max(0, 1 - used)
}

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [reports, visual, wbsNodes, milestones] = await Promise.all([
      client.value.wbsProgress(props.project.id, period.value),
      client.value.visualProgress(props.project.id, period.value),
      client.value.wbsNodes(props.project.id),
      client.value.milestones(props.project.id).catch(() => [])
    ])
    state.reports = reports || []
    state.visual = visual || []
    state.wbsNodes = wbsNodes || []
    state.milestones = milestones || []
  } catch (error) {
    state.error = error.message || '形象进度加载失败'
    state.reports = []
    state.visual = []
  } finally {
    state.loading = false
  }
}

function openReport() {
  const first = wbsOptions.value[0]
  reportForm.wbsId = first?.id || ''
  reportForm.period = period.value
  reportForm.percent = Math.round(Math.min(100, (first?.remaining || 1) * 100) * 0.5)
  reportForm.description = ''
  dialog.type = 'report'
  dialog.error = ''
}

function openVisual() {
  visualForm.period = period.value
  visualForm.milestoneId = ''
  visualForm.nodeName = ''
  visualForm.plannedPercent = 50
  visualForm.actualPercent = 0
  visualForm.description = ''
  dialog.type = 'visual'
  dialog.error = ''
}

function onMilestoneChange() {
  const milestone = state.milestones.find(item => item.id === visualForm.milestoneId)
  if (milestone) {
    visualForm.nodeName = milestone.name
  }
}

async function submitReport() {
  dialog.error = ''
  if (!reportForm.wbsId) {
    dialog.error = '请选择 WBS 节点'
    return
  }
  const percent = Number(reportForm.percent || 0) / 100
  if (!(percent > 0) || percent > 1) {
    dialog.error = '本期完成比例应在 0-100% 之间'
    return
  }
  saving.value = true
  try {
    await client.value.createWbsProgress(props.project.id, {
      wbsId: reportForm.wbsId,
      period: reportForm.period,
      reportedPercent: percent,
      description: reportForm.description
    })
    dialog.type = ''
    showToast('形象进度已填报为草稿')
    period.value = reportForm.period
    await load()
  } catch (error) {
    dialog.error = error.message || '填报失败'
  } finally {
    saving.value = false
  }
}

async function submitVisual() {
  dialog.error = ''
  const planned = Number(visualForm.plannedPercent || 0) / 100
  const actual = Number(visualForm.actualPercent || 0) / 100
  if (!visualForm.nodeName.trim()) {
    dialog.error = '请填写形象进度节点'
    return
  }
  if (planned < 0 || planned > 1 || actual < 0 || actual > 1) {
    dialog.error = '计划与实际完成比例应在 0-100% 之间'
    return
  }
  saving.value = true
  try {
    await client.value.createVisualProgress(props.project.id, {
      period: visualForm.period,
      milestoneId: visualForm.milestoneId || null,
      nodeName: visualForm.nodeName.trim(),
      plannedPercent: planned,
      actualPercent: actual,
      description: visualForm.description
    })
    dialog.type = ''
    showToast('形象进度已登记为草稿')
    period.value = visualForm.period
    await load()
  } catch (error) {
    dialog.error = error.message || '登记失败'
  } finally {
    saving.value = false
  }
}

async function submitReportAction(row) {
  try {
    await client.value.submitWbsProgress(row.id)
    showToast('形象进度已提交审批')
    await load()
  } catch (error) {
    showToast(error.message || '提交失败')
  }
}

function openApproval(row) {
  approval.open = true
  approval.row = row
  approval.error = ''
}

async function decide(payload) {
  approval.error = ''
  try {
    await client.value.decideWbsProgress(approval.row.id, payload)
    approval.open = false
    showToast(payload.decision === 'REJECT' ? '形象进度已驳回' : '形象进度已审批通过')
    await load()
  } catch (error) {
    approval.error = error.message || '审批失败'
  }
}

async function confirmVisual(row) {
  try {
    await client.value.confirmVisualProgress(row.id)
    showToast('形象进度已确认')
    await load()
  } catch (error) {
    showToast(error.message || '确认失败')
  }
}

watch(() => props.project.id, load)
watch(period, load)
onMounted(load)
</script>

<template>
  <section class="pm-stack">
    <div class="pm-stat-grid">
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">WBS 平均进度</span>
        <strong class="pm-stat-value">{{ percent(summary.wbs) }}</strong>
        <div class="pm-stat-foot"><span>已审批累计</span><span class="pm-muted">{{ latestByWbs.size }} 个节点</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">形象进度</span>
        <strong class="pm-stat-value">{{ percent(summary.visual) }}</strong>
        <div class="pm-stat-foot"><span>计划 {{ percent(summary.planned) }}</span>
          <span :class="summary.variance >= 0 ? 'pm-ok-text' : 'pm-danger-text'">
            {{ summary.variance >= 0 ? '超前' : '滞后' }} {{ percent(Math.abs(summary.variance)) }}
          </span>
        </div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">待审批填报</span>
        <strong class="pm-stat-value">{{ summary.pending }}</strong>
        <div class="pm-stat-foot"><span>形象进度待确认 {{ summary.visualDraft }}</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">计量期间</span>
        <strong class="pm-stat-value" style="font-size: 20px;">{{ period }}</strong>
        <div class="pm-stat-foot"><span>进度与产值共享期间口径</span></div>
      </div>
    </div>

    <div class="pm-toolbar">
      <div style="display: flex; gap: 10px; align-items: flex-end; flex-wrap: wrap;">
        <label class="pm-field" style="margin: 0;">
          <span class="pm-field-label">期间</span>
          <input v-model="period" class="pm-input" type="month" aria-label="形象进度期间" />
        </label>
        <button class="pm-btn small" type="button" @click="load">刷新</button>
      </div>
      <div style="display: flex; gap: 8px;">
        <button v-if="canWrite" class="pm-btn small copper" type="button" @click="openReport">
          + 填报 WBS 进度
        </button>
        <button v-if="canWrite" class="pm-btn small" type="button" @click="openVisual">
          + 登记形象进度
        </button>
      </div>
    </div>

    <StatusState v-if="state.loading" state="loading" title="正在加载 WBS 与形象进度…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="进度数据加载失败"
      :description="state.error"
      @retry="load"
    />

    <template v-else>
      <div class="pm-card">
        <div class="pm-card-head">
          <h3 class="pm-card-title">WBS 形象进度填报 <em>{{ state.reports.length }} 条</em></h3>
          <span class="pm-muted" style="font-size: 11.5px;">累计完成比例不得超过 100%，审批通过后计入产值进度</span>
        </div>
        <div class="pm-card-body">
          <StatusState
            v-if="!state.reports.length"
            state="empty"
            title="本期间尚未填报 WBS 进度"
            description="选择 WBS 节点填报本期完成比例，提交后由项目经理审批。"
          />
          <div v-else class="pm-table-wrap">
            <table class="pm-table">
              <thead>
                <tr>
                  <th>WBS / 工作包</th>
                  <th>期间</th>
                  <th class="is-right">本期比例</th>
                  <th style="min-width: 150px;">累计完成</th>
                  <th>状态</th>
                  <th>填报 / 审批</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in state.reports" :key="row.id">
                  <td>
                    <span class="pm-cell-main">{{ row.wbsCode }} · {{ row.wbsName }}</span>
                    <span class="pm-cell-sub">{{ row.description || '—' }}</span>
                  </td>
                  <td>{{ row.period }}</td>
                  <td class="is-right">{{ percent(row.reportedPercent) }}</td>
                  <td>
                    <div class="pm-progress"><span :style="`width: ${Math.min(100, row.cumulativePercent * 100)}%`"></span></div>
                    <span class="pm-cell-sub">{{ percent(row.cumulativePercent) }}</span>
                  </td>
                  <td><StatusBadge kind="progressReport" :value="row.status" /></td>
                  <td class="pm-muted" style="font-size: 11.5px;">
                    {{ row.reporterName || '—' }}
                    <span v-if="row.approver"> · {{ row.approver }}</span>
                    <span v-if="row.rejectReason" class="pm-danger-text"> · {{ row.rejectReason }}</span>
                  </td>
                  <td>
                    <button
                      v-if="canWrite && ['DRAFT', 'REJECTED'].includes(row.status)"
                      class="pm-link"
                      type="button"
                      @click="submitReportAction(row)"
                    >提交</button>
                    <button
                      v-if="canWrite && row.status === 'SUBMITTED'"
                      class="pm-link"
                      type="button"
                      @click="openApproval(row)"
                    >审批</button>
                    <span v-if="!canWrite" class="pm-muted">只读</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head">
          <h3 class="pm-card-title">形象进度节点 <em>{{ state.visual.length }} 个</em></h3>
          <span class="pm-muted" style="font-size: 11.5px;">按里程碑或关键节点登记计划与实际完成比例</span>
        </div>
        <div class="pm-card-body">
          <StatusState
            v-if="!state.visual.length"
            state="empty"
            title="本期间暂无形象进度"
            description="按里程碑登记现场形象完成情况，确认后用于产值与进度对比。"
          />
          <div v-else class="pm-table-wrap">
            <table class="pm-table">
              <thead>
                <tr>
                  <th>形象进度节点</th>
                  <th>期间</th>
                  <th class="is-right">计划</th>
                  <th class="is-right">实际</th>
                  <th class="is-right">偏差</th>
                  <th>状态</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in state.visual" :key="row.id">
                  <td>
                    <span class="pm-cell-main">{{ row.nodeName }}</span>
                    <span class="pm-cell-sub">{{ row.description || '—' }}</span>
                  </td>
                  <td>{{ row.period }}</td>
                  <td class="is-right">{{ percent(row.plannedPercent) }}</td>
                  <td class="is-right">{{ percent(row.actualPercent) }}</td>
                  <td class="is-right" :class="row.actualPercent >= row.plannedPercent ? 'pm-ok-text' : 'pm-danger-text'">
                    {{ percent(row.actualPercent - row.plannedPercent) }}
                  </td>
                  <td><StatusBadge kind="visualProgress" :value="row.status" /></td>
                  <td>
                    <button
                      v-if="canWrite && row.status === 'DRAFT'"
                      class="pm-link"
                      type="button"
                      @click="confirmVisual(row)"
                    >确认</button>
                    <span v-else class="pm-muted">{{ row.confirmedBy || '—' }}</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </template>

    <PermissionNote
      :notes="notes"
      title="进度填报与审批入口已按权限收起"
      description="当前角色可查看 WBS 与形象进度，维护需要以下授权："
    />

    <DrawerShell
      v-if="dialog.type === 'report'"
      title="填报 WBS 形象进度"
      :subtitle="`${project.no} · ${project.name}`"
      @close="dialog.type = ''"
    >
      <div class="pm-form-grid">
        <label class="pm-field span-2">
          <span class="pm-field-label">WBS 节点</span>
          <select v-model="reportForm.wbsId" class="pm-select" aria-label="WBS 节点">
            <option v-for="item in wbsOptions" :key="item.id" :value="item.id">
              {{ item.code }} · {{ item.name }}（剩余 {{ percent(item.remaining) }}）
            </option>
          </select>
        </label>
        <label class="pm-field">
          <span class="pm-field-label">期间</span>
          <input v-model="reportForm.period" class="pm-input" type="month" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">本期完成比例（%）</span>
          <input v-model.number="reportForm.percent" class="pm-input" type="number" min="0.01" max="100" step="0.01" />
        </label>
        <p class="pm-form-foot span-2">
          可填报上限 {{ percent(wbsOptions.find(item => item.id === reportForm.wbsId)?.remaining || 0) }}，
          提交后累计比例按未驳回填报合计。
        </p>
        <label class="pm-field span-2">
          <span class="pm-field-label">完成情况说明</span>
          <textarea v-model="reportForm.description" class="pm-textarea" rows="3" placeholder="现场完成内容、验收依据等"></textarea>
        </label>
      </div>
      <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
      <template #footer>
        <button class="pm-btn" type="button" @click="dialog.type = ''">取消</button>
        <button class="pm-btn primary" type="button" :disabled="saving" @click="submitReport">
          {{ saving ? '提交中…' : '保存草稿' }}
        </button>
      </template>
    </DrawerShell>

    <DrawerShell
      v-if="dialog.type === 'visual'"
      title="登记形象进度"
      :subtitle="`${project.no} · ${period}`"
      @close="dialog.type = ''"
    >
      <div class="pm-form-grid">
        <label class="pm-field">
          <span class="pm-field-label">关联里程碑</span>
          <select v-model="visualForm.milestoneId" class="pm-select" aria-label="关联里程碑" @change="onMilestoneChange">
            <option value="">不关联</option>
            <option v-for="item in state.milestones" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
        <label class="pm-field">
          <span class="pm-field-label">期间</span>
          <input v-model="visualForm.period" class="pm-input" type="month" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">形象进度节点</span>
          <input v-model="visualForm.nodeName" class="pm-input" type="text" maxlength="80" placeholder="如：主体结构封顶" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">计划完成（%）</span>
          <input v-model.number="visualForm.plannedPercent" class="pm-input" type="number" min="0" max="100" step="0.01" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">实际完成（%）</span>
          <input v-model.number="visualForm.actualPercent" class="pm-input" type="number" min="0" max="100" step="0.01" />
        </label>
        <label class="pm-field span-2">
          <span class="pm-field-label">说明</span>
          <textarea v-model="visualForm.description" class="pm-textarea" rows="3" placeholder="形象进度描述、现场影像编号等"></textarea>
        </label>
      </div>
      <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
      <template #footer>
        <button class="pm-btn" type="button" @click="dialog.type = ''">取消</button>
        <button class="pm-btn primary" type="button" :disabled="saving" @click="submitVisual">
          {{ saving ? '保存中…' : '保存草稿' }}
        </button>
      </template>
    </DrawerShell>

    <ApprovalDialog
      v-if="approval.open"
      title="审批 WBS 形象进度"
      :subtitle="`${approval.row?.wbsCode} · ${approval.row?.wbsName} · ${approval.row?.period}`"
      :error="approval.error"
      @close="approval.open = false"
      @submit="decide"
    />
  </section>
</template>
