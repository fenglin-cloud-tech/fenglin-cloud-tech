<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import {
  DISPATCH_STATUSES,
  MOM_PERMISSIONS,
  OPERATORS,
  SHIFTS,
  TEAMS,
  WORK_CENTER_LABELS
} from '../../constants'
import { executionActionStates, missingPermissionNotes } from '../../permissions'
import { dateText, integer, percent, timeText } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({
  total: 0, pending: 0, dispatched: 0, inProgress: 0, done: 0,
  planQty: 0, goodQty: 0, defectQty: 0, yieldRate: 0
})
const filters = reactive({ keyword: '', status: '', workCenter: '' })
const busyId = ref('')
const editing = ref(null)
const form = reactive({ team: '', operator: '', shift: 'A' })
const formError = ref('')

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.EXEC_WRITE]))
const workCenters = Object.entries(WORK_CENTER_LABELS).map(([value, label]) => ({ value, label }))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.executionDispatches({
      keyword: filters.keyword.trim(),
      status: filters.status,
      workCenter: filters.workCenter,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '派工任务加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

function actionOf(row) {
  return executionActionStates(row, { permissionSet: props.permissionSet }).dispatch
}

function openDispatch(row) {
  const action = actionOf(row)
  if (!action.allowed) {
    showToast(action.reason || '当前任务不可派工')
    return
  }
  editing.value = row
  form.team = row.team || ''
  form.operator = row.operator || ''
  form.shift = row.shift || 'A'
  formError.value = ''
}

async function submitDispatch() {
  if (!form.team) {
    formError.value = '请选择班组'
    return
  }
  if (!form.operator) {
    formError.value = '请选择操作工'
    return
  }
  busyId.value = editing.value.id
  try {
    await client.value.dispatchTask(editing.value.id, { ...form })
    showToast(`${editing.value.orderNo} 已派工至 ${form.operator}（${form.shift} 班）`)
    editing.value = null
    await load()
  } catch (error) {
    formError.value = error.message || '派工失败'
  } finally {
    busyId.value = ''
  }
}

let searchTimer = null
function onKeywordInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}

function resetFilters() {
  filters.keyword = ''
  filters.status = ''
  filters.workCenter = ''
  load()
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索派工任务</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索工单、物料、工序或班组" @input="onKeywordInput" />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按派工状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in DISPATCH_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>工作中心</span>
          <select v-model="filters.workCenter" aria-label="按工作中心筛选" @change="load">
            <option value="">全部工作中心</option>
            <option v-for="item in workCenters" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>派工任务</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>待派工 {{ integer(summary.pending) }} · 生产中 {{ integer(summary.inProgress) }}</em>
      </div>
      <div class="mom-metric">
        <span>计划数量</span>
        <strong>{{ integer(summary.planQty) }}</strong>
        <em>已派工 {{ integer(summary.dispatched) }} 单</em>
      </div>
      <div class="mom-metric">
        <span>累计良品 / 不良</span>
        <strong>{{ integer(summary.goodQty) }} / {{ integer(summary.defectQty) }}</strong>
        <em>报工口径，含当班累计</em>
      </div>
      <div class="mom-metric">
        <span>直通率</span>
        <strong :class="summary.yieldRate >= 0.97 ? 'is-ok' : 'is-warn'">{{ percent(summary.yieldRate) }}</strong>
        <em>良品 /（良品 + 不良）</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载派工任务…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="派工任务加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的派工任务"
      description="调整筛选条件；派工任务来自已下达工单的工序拆分。"
    >
      <template #action>
        <button class="mom-btn" type="button" @click="resetFilters">清空筛选</button>
      </template>
    </StatusState>

    <div v-else class="mom-card">
      <div class="mom-table-wrap">
        <table class="mom-table">
          <thead>
            <tr>
              <th>工单 / 物料</th>
              <th>工序</th>
              <th>工作中心</th>
              <th>计划数量</th>
              <th>已报工（良品 / 不良）</th>
              <th>班组 / 操作工</th>
              <th class="mom-hide-md">计划周期</th>
              <th>状态</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id">
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ row.orderNo }}</code>
                  <span class="mom-cell-sub">{{ row.materialCode }} · {{ row.materialName }}</span>
                </div>
              </td>
              <td>
                <span class="mom-seq">{{ row.operationSeq }}</span>
                {{ row.operationName }}
              </td>
              <td>
                <div class="mom-cell-title">
                  <span>{{ row.workCenterName }}</span>
                  <code class="mom-cell-no">{{ row.workCenterCode }}</code>
                </div>
              </td>
              <td class="mom-num">{{ integer(row.planQty) }}</td>
              <td class="mom-num">
                <span class="mom-strong">{{ integer(row.reportedGood) }}</span>
                <span class="mom-muted"> / </span>
                <span :class="row.reportedDefect ? 'mom-danger-text' : 'mom-muted'">{{ integer(row.reportedDefect) }}</span>
              </td>
              <td>
                <div v-if="row.operator" class="mom-cell-title">
                  <span>{{ row.operator }}</span>
                  <span class="mom-cell-sub">{{ row.teamName || row.team }} · {{ row.shift }} 班</span>
                </div>
                <span v-else class="mom-muted">未派工</span>
              </td>
              <td class="mom-hide-md mom-num mom-muted">
                {{ dateText(row.planStart) }} → {{ dateText(row.planEnd) }}
              </td>
              <td><StatusBadge kind="dispatch" :value="row.status" /></td>
              <td class="mom-col-actions">
                <button
                  v-if="row.status === 'PENDING' && actionOf(row).visible"
                  class="mom-link"
                  type="button"
                  :disabled="!actionOf(row).allowed || busyId === row.id"
                  :title="actionOf(row).allowed ? '派工至班组与操作工' : actionOf(row).reason"
                  @click="openDispatch(row)"
                >
                  派工
                </button>
                <span v-else-if="row.status === 'PENDING'" class="mom-muted">只读</span>
                <span v-else class="mom-muted">{{ row.status === 'DONE' ? '已完工' : '已派工' }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 个派工任务，派工后由操作工在「工序报工」提交良品与不良</span>
        <span class="mom-muted">派工动作需 <code>mom:execution:write</code>，仅待派工任务可操作</span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="派工入口已按权限收起"
      description="当前角色可查看派工任务；派工动作需要以下授权："
    />

    <ModalShell
      v-if="editing"
      title="工单派工"
      :subtitle="`${editing.orderNo} · ${editing.materialName} · 工序 ${editing.operationSeq} ${editing.operationName}`"
      width="560px"
      @close="editing = null"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>班组</span>
          <select v-model="form.team" aria-label="选择班组">
            <option value="">请选择班组</option>
            <option v-for="item in TEAMS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>操作工</span>
          <select v-model="form.operator" aria-label="选择操作工">
            <option value="">请选择操作工</option>
            <option v-for="item in OPERATORS" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>班次</span>
          <select v-model="form.shift" aria-label="选择班次">
            <option v-for="item in SHIFTS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>计划数量</span>
          <input :value="`${integer(editing.planQty)} ${editing.unit || ''}`" type="text" readonly />
        </label>
        <label class="mom-field mom-field-full">
          <span>工作中心</span>
          <input :value="`${editing.workCenterName}（${editing.workCenterCode}）`" type="text" readonly />
        </label>
      </div>
      <p class="mom-form-hint">
        派工后任务状态变为「已派工」，操作工可在 MES 终端按条码报工；计划周期
        {{ dateText(editing.planStart) }} → {{ dateText(editing.planEnd) }}，最近报工 {{ timeText(editing.lastReportAt) }}。
      </p>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="editing = null">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busyId === editing.id" @click="submitDispatch">
          {{ busyId === editing.id ? '派工中…' : '确认派工' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
