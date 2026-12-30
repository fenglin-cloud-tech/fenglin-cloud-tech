<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import DrawerShell from '../DrawerShell.vue'
import ApprovalDialog from '../ApprovalDialog.vue'
import { PM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes } from '../../permissions'
import { compactCurrency, currency, dateText, percent, today } from '../../format'

const props = defineProps({
  project: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('pm')

const state = reactive({
  loading: true,
  error: '',
  sheets: [],
  boqItems: [],
  changeOrders: [],
  outputValue: null
})
const period = ref(today().slice(0, 7))
const selected = ref(null)
const dialog = reactive({ type: '', error: '' })
const saving = ref(false)
const approval = reactive({ open: false, row: null, error: '' })
const form = reactive({
  period: today().slice(0, 7),
  measurementDate: today(),
  retentionRate: 5,
  remark: '',
  lines: []
})

const notes = computed(() => missingPermissionNotes(props.permissionSet, [PM_PERMISSIONS.PROJECT_WRITE]))

const output = computed(() => state.outputValue || {})

const summary = computed(() => ({
  contract: output.value.contractAmount || 0,
  changes: output.value.approvedChangeAmount || 0,
  measured: output.value.cumulativeMeasuredAmount || 0,
  payable: output.value.payableAmount || 0,
  percent: output.value.measuredPercent || 0,
  wbs: output.value.wbsProgress || 0,
  visual: output.value.visualProgress || 0,
  subcontract: output.value.subcontractMeasuredAmount || 0
}))

const approvedChanges = computed(() =>
  state.changeOrders.filter(item => item.status === 'APPROVED'))

function boqAvailable(item) {
  return Math.max(0, Number(item.contractQuantity || 0) + Number(item.changeQuantity || 0)
    - Number(item.measuredQuantity || 0))
}

function maxForLine(line) {
  if (line.sourceType === 'CHANGE') {
    const order = approvedChanges.value.find(item => item.id === line.changeOrderId)
    if (!order) {
      return 0
    }
    return Math.max(0, Number(order.quantityDelta || 1) - Number(order.measuredQuantity || 0))
  }
  const item = state.boqItems.find(row => row.id === line.boqItemId)
  return item ? boqAvailable(item) : 0
}

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [sheets, boqItems, changeOrders, outputValue] = await Promise.all([
      client.value.measurementSheets(props.project.id, { period: period.value }),
      client.value.boqItems(props.project.id),
      client.value.changeOrders(props.project.id),
      client.value.outputValue(props.project.id)
    ])
    state.sheets = sheets || []
    state.boqItems = boqItems || []
    state.changeOrders = changeOrders || []
    state.outputValue = outputValue || null
    if (selected.value && !state.sheets.some(item => item.id === selected.value.id)) {
      selected.value = null
    }
  } catch (error) {
    state.error = error.message || '月度计量加载失败'
    state.sheets = []
  } finally {
    state.loading = false
  }
}

function openCreate() {
  form.period = period.value
  form.measurementDate = today()
  form.retentionRate = 5
  form.remark = ''
  form.lines = []
  addLine('BOQ')
  dialog.type = 'create'
  dialog.error = ''
}

function addLine(sourceType) {
  if (sourceType === 'CHANGE') {
    form.lines.push({
      sourceType: 'CHANGE',
      boqItemId: '',
      changeOrderId: approvedChanges.value[0]?.id || '',
      currentQuantity: 1
    })
  } else {
    form.lines.push({
      sourceType: 'BOQ',
      boqItemId: state.boqItems[0]?.id || '',
      changeOrderId: '',
      currentQuantity: 0
    })
  }
}

function removeLine(index) {
  form.lines.splice(index, 1)
}

function lineAmount(line) {
  if (line.sourceType === 'CHANGE') {
    const order = approvedChanges.value.find(item => item.id === line.changeOrderId)
    if (!order) {
      return 0
    }
    const quantityDelta = Number(order.quantityDelta || 1)
    return Number(line.currentQuantity || 0) * (quantityDelta > 0 ? Number(order.amount || 0) / quantityDelta : 0)
  }
  const item = state.boqItems.find(row => row.id === line.boqItemId)
  return Number(line.currentQuantity || 0) * Number(item?.unitPrice || 0)
}

const formPreview = computed(() => {
  const gross = form.lines.reduce((total, line) => total + lineAmount(line), 0)
  const retention = gross * Number(form.retentionRate || 0) / 100
  return { gross, retention, payable: gross - retention }
})

async function submit() {
  dialog.error = ''
  if (!form.period) {
    dialog.error = '请选择计量期间'
    return
  }
  const lines = form.lines.filter(line =>
    (line.sourceType === 'BOQ' && line.boqItemId) || (line.sourceType === 'CHANGE' && line.changeOrderId))
  if (!lines.length) {
    dialog.error = '请至少选择一条清单或变更明细'
    return
  }
  if (lines.some(line => !(Number(line.currentQuantity) > 0))) {
    dialog.error = '本期计量数量必须大于 0'
    return
  }
  if (lines.some(line => Number(line.currentQuantity) > maxForLine(line) + 0.0001)) {
    dialog.error = '本期计量数量超过可计量数量'
    return
  }
  saving.value = true
  try {
    await client.value.createMeasurementSheet({
      projectId: props.project.id,
      contractId: props.project.contractId || null,
      period: form.period,
      measurementDate: form.measurementDate,
      retentionRate: Number(form.retentionRate || 0) / 100,
      remark: form.remark,
      lines: lines.map(line => ({
        boqItemId: line.sourceType === 'BOQ' ? line.boqItemId : null,
        changeOrderId: line.sourceType === 'CHANGE' ? line.changeOrderId : null,
        currentQuantity: Number(line.currentQuantity)
      }))
    })
    dialog.type = ''
    showToast('计量单已保存为草稿')
    period.value = form.period
    await load()
  } catch (error) {
    dialog.error = error.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function submitSheet(row) {
  try {
    await client.value.submitMeasurementSheet(row.id)
    showToast('计量单已提交审批')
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
    const updated = await client.value.decideMeasurementSheet(approval.row.id, payload)
    approval.open = false
    showToast(payload.decision === 'REJECT' ? '计量单已驳回' : '计量单已批准，产值已更新')
    await load()
    if (updated?.id) {
      selected.value = state.sheets.find(item => item.id === updated.id) || null
    }
  } catch (error) {
    approval.error = error.message || '审批失败'
  }
}

watch(() => props.project.id, load)
watch(period, load)
onMounted(load)
</script>

<template>
  <section class="pm-stack">
    <div class="pm-stat-grid cols-5">
      <div class="pm-stat">
        <span class="pm-stat-label">合同金额</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.contract) }}</strong>
        <div class="pm-stat-foot"><span>含已批准变更 {{ compactCurrency(summary.changes) }}</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">累计计量产值</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.measured) }}</strong>
        <div class="pm-stat-foot"><span>计量率 {{ percent(summary.percent) }}</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">累计应付</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.payable) }}</strong>
        <div class="pm-stat-foot"><span>已扣除质保金</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">WBS / 形象进度</span>
        <strong class="pm-stat-value">{{ percent(summary.wbs) }} / {{ percent(summary.visual) }}</strong>
        <div class="pm-stat-foot"><span>已审批填报口径</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">分包已计量</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(summary.subcontract) }}</strong>
        <div class="pm-stat-foot"><span>已确认分包计量</span></div>
      </div>
    </div>

    <div class="pm-toolbar">
      <div style="display: flex; gap: 10px; align-items: flex-end;">
        <label class="pm-field" style="margin: 0;">
          <span class="pm-field-label">期间</span>
          <input v-model="period" class="pm-input" type="month" aria-label="计量期间" />
        </label>
        <button class="pm-btn small" type="button" @click="load">刷新</button>
      </div>
      <button v-if="canWrite" class="pm-btn small copper" type="button" @click="openCreate">
        + 新建月度计量单
      </button>
    </div>

    <StatusState v-if="state.loading" state="loading" title="正在加载月度计量与产值…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="计量与产值加载失败"
      :description="state.error"
      @retry="load"
    />

    <template v-else>
      <div class="pm-card">
        <div class="pm-card-head">
          <h3 class="pm-card-title">月度计量单 <em>{{ state.sheets.length }} 张</em></h3>
          <span class="pm-muted" style="font-size: 11.5px;">批准后计入累计计量产值，质保金按比例暂扣</span>
        </div>
        <div class="pm-card-body">
          <StatusState
            v-if="!state.sheets.length"
            state="empty"
            title="本期间暂无计量单"
            description="按 BOQ 与已批准变更填报本期完成量，提交后由项目经理审批。"
          />
          <div v-else class="pm-table-wrap">
            <table class="pm-table">
              <thead>
                <tr>
                  <th>计量单号</th>
                  <th>期间</th>
                  <th class="is-right">清单金额</th>
                  <th class="is-right">变更金额</th>
                  <th class="is-right">质保金</th>
                  <th class="is-right">应付金额</th>
                  <th>状态</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in state.sheets" :key="row.id">
                  <td>
                    <span class="pm-cell-main">{{ row.sheetNo }}</span>
                    <span class="pm-cell-sub">计量日 {{ dateText(row.measurementDate) }}</span>
                  </td>
                  <td>{{ row.period }}</td>
                  <td class="is-right">{{ currency(row.boqAmount) }}</td>
                  <td class="is-right">{{ currency(row.changeAmount) }}</td>
                  <td class="is-right">{{ currency(row.retentionAmount) }}</td>
                  <td class="is-right">{{ currency(row.payableAmount) }}</td>
                  <td><StatusBadge kind="measurement" :value="row.status" /></td>
                  <td>
                    <button class="pm-link" type="button" @click="selected = row">明细</button>
                    <button
                      v-if="canWrite && ['DRAFT', 'REJECTED'].includes(row.status)"
                      class="pm-link"
                      type="button"
                      @click="submitSheet(row)"
                    >提交</button>
                    <button
                      v-if="canWrite && row.status === 'SUBMITTED'"
                      class="pm-link"
                      type="button"
                      @click="openApproval(row)"
                    >审批</button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <div v-if="selected" class="pm-card">
        <div class="pm-card-head">
          <h3 class="pm-card-title">{{ selected.sheetNo }} 明细</h3>
          <button class="pm-close" type="button" @click="selected = null">关闭</button>
        </div>
        <div class="pm-card-body">
          <div class="pm-table-wrap">
            <table class="pm-table">
              <thead>
                <tr>
                  <th>来源</th>
                  <th>清单 / 变更</th>
                  <th class="is-right">本期数量</th>
                  <th class="is-right">累计数量</th>
                  <th class="is-right">单价</th>
                  <th class="is-right">金额</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="line in selected.lines" :key="line.id">
                  <td>{{ line.sourceType === 'CHANGE' ? '变更签证' : '清单' }}</td>
                  <td>
                    <span class="pm-cell-main">{{ line.boqItemName }}</span>
                    <span class="pm-cell-sub"><span class="pm-cell-no">{{ line.boqItemCode || '—' }}</span></span>
                  </td>
                  <td class="is-right">{{ line.currentQuantity }}</td>
                  <td class="is-right">{{ line.cumulativeQuantity }}</td>
                  <td class="is-right">{{ currency(line.unitPrice) }}</td>
                  <td class="is-right">{{ currency(line.amount) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p class="pm-form-foot">
            合计 {{ currency(selected.grossAmount) }} · 质保金 {{ percent(selected.retentionRate) }}
            （{{ currency(selected.retentionAmount) }}） · 应付 {{ currency(selected.payableAmount) }}
          </p>
        </div>
      </div>
    </template>

    <PermissionNote
      :notes="notes"
      title="计量单维护入口已按权限收起"
      description="当前角色可查看计量与产值，填报与审批需要以下授权："
    />

    <DrawerShell
      v-if="dialog.type === 'create'"
      title="新建月度计量单"
      :subtitle="`${project.no} · ${project.name}`"
      wide
      @close="dialog.type = ''"
    >
      <div class="pm-form-grid">
        <label class="pm-field">
          <span class="pm-field-label">期间</span>
          <input v-model="form.period" class="pm-input" type="month" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">计量日期</span>
          <input v-model="form.measurementDate" class="pm-input" type="date" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">质保金比例（%）</span>
          <input v-model.number="form.retentionRate" class="pm-input" type="number" min="0" max="100" step="0.01" />
        </label>
        <label class="pm-field">
          <span class="pm-field-label">备注</span>
          <input v-model="form.remark" class="pm-input" type="text" maxlength="120" />
        </label>
      </div>

      <div class="pm-card" style="margin-top: 14px;">
        <div class="pm-card-head">
          <h3 class="pm-card-title">计量明细</h3>
          <div style="display: flex; gap: 8px;">
            <button class="pm-btn small" type="button" @click="addLine('BOQ')">+ 清单行</button>
            <button class="pm-btn small" type="button" @click="addLine('CHANGE')">+ 变更行</button>
          </div>
        </div>
        <div class="pm-card-body">
          <div v-for="(line, index) in form.lines" :key="index" class="pm-form-grid" style="align-items: end;">
            <label class="pm-field">
              <span class="pm-field-label">行类型</span>
              <select v-model="line.sourceType" class="pm-select">
                <option value="BOQ">清单</option>
                <option value="CHANGE">变更签证</option>
              </select>
            </label>
            <label v-if="line.sourceType === 'BOQ'" class="pm-field">
              <span class="pm-field-label">清单项</span>
              <select v-model="line.boqItemId" class="pm-select" aria-label="计量清单项">
                <option v-for="item in state.boqItems" :key="item.id" :value="item.id">
                  {{ item.itemCode }} · {{ item.name }}（可计量 {{ boqAvailable(item) }}）
                </option>
              </select>
            </label>
            <label v-else class="pm-field">
              <span class="pm-field-label">变更签证</span>
              <select v-model="line.changeOrderId" class="pm-select" aria-label="计量变更签证">
                <option v-for="item in approvedChanges" :key="item.id" :value="item.id">
                  {{ item.changeNo }} · {{ item.title }}
                </option>
              </select>
            </label>
            <label class="pm-field">
              <span class="pm-field-label">本期数量（可计 {{ maxForLine(line) }}）</span>
              <input v-model.number="line.currentQuantity" class="pm-input" type="number" min="0" step="0.0001" />
            </label>
            <div class="pm-field">
              <span class="pm-field-label">金额</span>
              <strong>{{ currency(lineAmount(line)) }}</strong>
            </div>
            <div class="pm-field">
              <button class="pm-btn small danger" type="button" @click="removeLine(index)">删除</button>
            </div>
          </div>
          <p class="pm-form-foot">
            合计 {{ currency(formPreview.gross) }} · 质保金 {{ currency(formPreview.retention) }}
            · 应付 {{ currency(formPreview.payable) }}
          </p>
        </div>
      </div>
      <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
      <template #footer>
        <button class="pm-btn" type="button" @click="dialog.type = ''">取消</button>
        <button class="pm-btn primary" type="button" :disabled="saving" @click="submit">
          {{ saving ? '保存中…' : '保存草稿' }}
        </button>
      </template>
    </DrawerShell>

    <ApprovalDialog
      v-if="approval.open"
      title="审批月度计量单"
      :subtitle="`${approval.row?.sheetNo} · ${approval.row?.period} · 应付 ${currency(approval.row?.payableAmount || 0)}`"
      :error="approval.error"
      @close="approval.open = false"
      @submit="decide"
    />
  </section>
</template>
