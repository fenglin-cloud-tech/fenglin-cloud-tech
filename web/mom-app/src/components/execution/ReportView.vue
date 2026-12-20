<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import { DEFECT_REASONS, MOM_PERMISSIONS } from '../../constants'
import { executionActionStates, missingPermissionNotes } from '../../permissions'
import { decimal, integer, percent, timeText } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const reports = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, goodQty: 0, defectQty: 0, workHours: 0, defectRate: 0 })
const filter = reactive({ keyword: '' })
const editing = ref(null)
const form = reactive({ goodQty: '', defectQty: '', workHours: '', defectReason: 'SOLDER', operator: '' })
const formError = ref('')
const busy = ref(false)

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.EXEC_WRITE]))

const reportable = computed(() => state.items.filter(row => ['DISPATCHED', 'IN_PROGRESS'].includes(row.status)))
const remainingOf = row => Math.max(0, row.planQty - row.reportedGood - row.reportedDefect)

async function loadTasks() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.executionDispatches({ keyword: filter.keyword.trim(), size: 100 })
    state.items = data.items || []
    state.total = data.total || 0
  } catch (error) {
    state.error = error.message || '待报工任务加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

async function loadReports() {
  reports.loading = true
  reports.error = ''
  try {
    const data = await client.value.executionReports({ size: 50 })
    reports.items = data.items || []
    reports.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    reports.error = error.message || '报工记录加载失败'
    reports.items = []
  } finally {
    reports.loading = false
  }
}

function actionOf(row) {
  return executionActionStates(row, { permissionSet: props.permissionSet }).report
}

function openReport(row) {
  const action = actionOf(row)
  if (!action.allowed) {
    showToast(action.reason || '当前任务不可报工')
    return
  }
  editing.value = row
  form.goodQty = String(remainingOf(row))
  form.defectQty = '0'
  form.workHours = ''
  form.defectReason = 'SOLDER'
  form.operator = row.operator || ''
  formError.value = ''
}

async function submit() {
  const good = Number(form.goodQty || 0)
  const defect = Number(form.defectQty || 0)
  const hours = Number(form.workHours || 0)
  if (good < 0 || defect < 0 || good + defect <= 0) {
    formError.value = '良品与不良数量之和必须大于 0'
    return
  }
  if (good + defect > remainingOf(editing.value)) {
    formError.value = `报工数量不能超过剩余计划 ${remainingOf(editing.value)}`
    return
  }
  if (!(hours > 0)) {
    formError.value = '请填写有效工时（小时）'
    return
  }
  busy.value = true
  try {
    await client.value.submitReport({
      dispatchId: editing.value.id,
      orderNo: editing.value.orderNo,
      goodQty: good,
      defectQty: defect,
      workHours: hours,
      defectReason: defect > 0 ? form.defectReason : '',
      operator: form.operator
    })
    showToast(`${editing.value.orderNo} 报工成功：良品 ${good}、不良 ${defect}、工时 ${decimal(hours, 1)}h`)
    editing.value = null
    await Promise.all([loadTasks(), loadReports()])
  } catch (error) {
    formError.value = error.message || '报工失败'
  } finally {
    busy.value = false
  }
}

let searchTimer = null
function onKeywordInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(loadTasks, 280)
}

onMounted(() => {
  loadTasks()
  loadReports()
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>当期报工单</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>含良品、不良与工时</em>
      </div>
      <div class="mom-metric">
        <span>累计良品</span>
        <strong class="is-ok">{{ integer(summary.goodQty) }}</strong>
        <em>已入在制与成品批次</em>
      </div>
      <div class="mom-metric">
        <span>累计不良</span>
        <strong class="is-danger">{{ integer(summary.defectQty) }}</strong>
        <em>不良率 {{ percent(summary.defectRate) }}</em>
      </div>
      <div class="mom-metric">
        <span>投入工时</span>
        <strong>{{ decimal(summary.workHours, 1) }}h</strong>
        <em>可直接归集至工单成本</em>
      </div>
    </div>

    <div class="mom-panel-head mom-card" style="border-radius: 14px;">
      <div>
        <h3 style="margin: 0;">待报工任务</h3>
        <p class="mom-muted" style="margin: 3px 0 0; font-size: 11px;">
          已派工与生产中的任务可提交报工，完工任务不再显示报工入口。
        </p>
      </div>
      <label class="mom-field mom-search">
        <span class="mom-sr-only">搜索待报工任务</span>
        <input v-model="filter.keyword" type="search" placeholder="搜索工单、物料或工序" @input="onKeywordInput" />
      </label>
    </div>

    <StatusState v-if="state.loading" title="正在加载待报工任务…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="待报工任务加载失败"
      :description="state.error"
      @retry="loadTasks"
    />
    <StatusState
      v-else-if="!reportable.length"
      state="empty"
      title="没有可报工的任务"
      description="请先在「工单派工」完成派工，再由操作工提交报工。"
    />

    <div v-else class="mom-card">
      <div class="mom-table-wrap">
        <table class="mom-table">
          <thead>
            <tr>
              <th>工单 / 物料</th>
              <th>工序</th>
              <th>工作中心</th>
              <th>计划 / 已报</th>
              <th>剩余可报</th>
              <th>操作工</th>
              <th>状态</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in reportable" :key="row.id">
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ row.orderNo }}</code>
                  <span class="mom-cell-sub">{{ row.materialName }}</span>
                </div>
              </td>
              <td><span class="mom-seq">{{ row.operationSeq }}</span>{{ row.operationName }}</td>
              <td>{{ row.workCenterName }}</td>
              <td class="mom-num">{{ integer(row.planQty) }} / {{ integer(row.reportedGood + row.reportedDefect) }}</td>
              <td class="mom-num mom-strong">{{ integer(remainingOf(row)) }}</td>
              <td>{{ row.operator || '—' }}</td>
              <td><StatusBadge kind="dispatch" :value="row.status" /></td>
              <td class="mom-col-actions">
                <button
                  v-if="actionOf(row).visible"
                  class="mom-link"
                  type="button"
                  :disabled="!actionOf(row).allowed"
                  :title="actionOf(row).allowed ? '提交工序报工' : actionOf(row).reason"
                  @click="openReport(row)"
                >
                  报工
                </button>
                <span v-else class="mom-muted">只读</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="mom-card">
      <div class="mom-panel-head">
        <h3>最近报工记录</h3>
        <span class="mom-muted" style="font-size: 10.5px;">按报工时间倒序，最多展示 50 条</span>
      </div>
      <StatusState v-if="reports.loading" title="正在加载报工记录…" />
      <StatusState
        v-else-if="reports.error"
        state="error"
        title="报工记录加载失败"
        :description="reports.error"
        @retry="loadReports"
      />
      <StatusState
        v-else-if="!reports.items.length"
        state="empty"
        title="暂无报工记录"
        description="提交第一条报工后即可在此查看良品、不良与工时明细。"
      />
      <div v-else class="mom-table-wrap">
        <table class="mom-table mom-table-compact">
          <thead>
            <tr>
              <th>报工单号</th>
              <th>工单</th>
              <th>工序</th>
              <th>良品</th>
              <th>不良</th>
              <th class="mom-hide-md">不良原因</th>
              <th>工时</th>
              <th>操作工</th>
              <th class="mom-hide-sm">报工时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in reports.items" :key="row.id">
              <td><code class="mom-cell-no">{{ row.reportNo }}</code></td>
              <td>{{ row.orderNo }}</td>
              <td>{{ row.operationName }}</td>
              <td class="mom-num mom-strong">{{ integer(row.goodQty) }}</td>
              <td class="mom-num" :class="row.defectQty ? 'mom-danger-text' : 'mom-muted'">{{ integer(row.defectQty) }}</td>
              <td class="mom-hide-md">
                <span v-if="row.defectReason">{{ (DEFECT_REASONS.find(item => item.value === row.defectReason) || {}).label || row.defectReason }}</span>
                <span v-else class="mom-muted">—</span>
              </td>
              <td class="mom-num">{{ decimal(row.workHours, 1) }}h</td>
              <td>{{ row.operator }}</td>
              <td class="mom-hide-sm mom-muted">{{ timeText(row.reportedAt) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="报工入口已按权限收起"
      description="当前角色可查看派工与报工数据；提交报工需要以下授权："
    />

    <ModalShell
      v-if="editing"
      title="工序报工"
      :subtitle="`${editing.orderNo} · 工序 ${editing.operationSeq} ${editing.operationName}`"
      width="560px"
      @close="editing = null"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>良品数量</span>
          <input v-model="form.goodQty" type="number" min="0" :max="remainingOf(editing)" />
        </label>
        <label class="mom-field">
          <span>不良数量</span>
          <input v-model="form.defectQty" type="number" min="0" :max="remainingOf(editing)" />
        </label>
        <label class="mom-field">
          <span>投入工时（小时）</span>
          <input v-model="form.workHours" type="number" min="0" step="0.5" placeholder="如 8" />
        </label>
        <label class="mom-field">
          <span>不良原因</span>
          <select v-model="form.defectReason" :disabled="Number(form.defectQty || 0) === 0">
            <option v-for="item in DEFECT_REASONS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field mom-field-full">
          <span>操作工</span>
          <input v-model="form.operator" type="text" placeholder="默认取派工操作工" />
        </label>
      </div>
      <p class="mom-form-hint">
        剩余可报 {{ integer(remainingOf(editing)) }}；良品入在制，不良按原因归集至质量损失，
        工时计入工单成本。提交后任务状态自动更新。
      </p>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="editing = null">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busy" @click="submit">
          {{ busy ? '提交中…' : '提交报工' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
