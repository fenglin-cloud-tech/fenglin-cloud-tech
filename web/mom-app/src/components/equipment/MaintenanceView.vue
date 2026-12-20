<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import {
  MAINTENANCE_STATUSES,
  MAINTENANCE_TYPES,
  MOM_PERMISSIONS
} from '../../constants'
import { equipmentActionStates, missingPermissionNotes } from '../../permissions'
import { dateText, integer, percent, timeText } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, pending: 0, overdue: 0, done: 0, compliance: 0 })
const filters = reactive({ keyword: '', status: '', type: '' })
const editing = ref(null)
const busy = ref(false)
const formError = ref('')
const form = reactive({ result: 'OK', remark: '', operator: '' })

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.EQUIPMENT_WRITE]))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.maintenancePlans({
      keyword: filters.keyword.trim(),
      status: filters.status,
      type: filters.type,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '点检保养计划加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

function actionOf(row) {
  return equipmentActionStates(row, { permissionSet: props.permissionSet }).execute
}

function openExecute(row) {
  const action = actionOf(row)
  if (!action.allowed) {
    showToast(action.reason || '当前计划不可执行')
    return
  }
  editing.value = row
  form.result = 'OK'
  form.remark = ''
  form.operator = row.owner || ''
  formError.value = ''
}

async function submit() {
  busy.value = true
  try {
    await client.value.executeMaintenance(editing.value.id, { ...form })
    showToast(
      form.result === 'NG'
        ? `${editing.value.equipmentName} 点检异常已记录，并自动生成维修工单`
        : `${editing.value.planNo} 点检保养已完成`
    )
    editing.value = null
    await load()
  } catch (error) {
    formError.value = error.message || '点检执行失败'
  } finally {
    busy.value = false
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
  filters.type = ''
  load()
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索保养计划</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索计划号、设备或责任人" @input="onKeywordInput" />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按计划状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in MAINTENANCE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>类型</span>
          <select v-model="filters.type" aria-label="按保养类型筛选" @change="load">
            <option value="">全部类型</option>
            <option v-for="item in MAINTENANCE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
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
        <span>计划总数</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>日常点检 / 周保养 / 月保养</em>
      </div>
      <div class="mom-metric">
        <span>逾期未执行</span>
        <strong :class="summary.overdue ? 'is-danger' : ''">{{ integer(summary.overdue) }}</strong>
        <em>需优先安排停线保养</em>
      </div>
      <div class="mom-metric">
        <span>本期已完成</span>
        <strong class="is-ok">{{ integer(summary.done) }}</strong>
        <em>待执行 {{ integer(summary.pending) }}</em>
      </div>
      <div class="mom-metric">
        <span>TPM 达成率</span>
        <strong :class="summary.compliance >= 0.9 ? 'is-ok' : 'is-warn'">{{ percent(summary.compliance) }}</strong>
        <em>按计划完成数 / 计划总数</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载点检保养计划…" />
    <StatusState v-else-if="state.error" state="error" title="点检保养计划加载失败" :description="state.error" @retry="load" />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的保养计划"
      description="调整筛选条件；保养计划按设备类型与周期自动生成。"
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
              <th>计划号</th>
              <th>设备</th>
              <th>类型</th>
              <th>点检项</th>
              <th>下次到期</th>
              <th class="mom-hide-md">上次执行</th>
              <th class="mom-hide-sm">责任人</th>
              <th>状态</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id">
              <td><code class="mom-cell-no">{{ row.planNo }}</code></td>
              <td>
                <div class="mom-cell-title">
                  <span>{{ row.equipmentName }}</span>
                  <code class="mom-cell-no">{{ row.equipmentCode }}</code>
                </div>
              </td>
              <td><span class="mom-badge gray">{{ (MAINTENANCE_TYPES.find(item => item.value === row.type) || {}).label || row.type }}</span></td>
              <td>
                <div class="mom-param-list">
                  <span v-for="item in row.items.slice(0, 2)" :key="item.name" class="mom-param-chip">{{ item.name }}</span>
                  <span v-if="row.items.length > 2" class="mom-muted" style="font-size: 10px;">+{{ row.items.length - 2 }}</span>
                </div>
              </td>
              <td class="mom-num" :class="{ 'mom-danger-text': row.status === 'OVERDUE' }">{{ dateText(row.nextDue) }}</td>
              <td class="mom-hide-md mom-muted">{{ timeText(row.lastDoneAt) }}</td>
              <td class="mom-hide-sm">{{ row.owner }}</td>
              <td><StatusBadge kind="maintenance" :value="row.status" /></td>
              <td class="mom-col-actions">
                <button
                  v-if="row.status !== 'DONE' && actionOf(row).visible"
                  class="mom-link"
                  type="button"
                  :disabled="!actionOf(row).allowed"
                  :title="actionOf(row).allowed ? '执行点检与保养' : actionOf(row).reason"
                  @click="openExecute(row)"
                >
                  执行
                </button>
                <span v-else-if="row.status === 'DONE'" class="mom-muted">已完成</span>
                <span v-else class="mom-muted">只读</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 条计划，点检发现异常会自动生成维修工单</span>
        <span class="mom-muted">执行动作需 <code>mom:equipment:write</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="点检执行入口已按权限收起"
      description="当前角色可查看点检与保养计划；执行动作需要以下授权："
    />

    <ModalShell
      v-if="editing"
      title="执行点检保养"
      :subtitle="`${editing.planNo} · ${editing.equipmentName} · ${(MAINTENANCE_TYPES.find(item => item.value === editing.type) || {}).label || editing.type}`"
      width="580px"
      @close="editing = null"
    >
      <div class="mom-checklist">
        <div v-for="(item, index) in editing.items" :key="item.name" class="mom-checklist-item">
          <span class="mom-checklist-seq">{{ index + 1 }}</span>
          <div>
            <strong>{{ item.name }}</strong>
            <em>标准：{{ item.standard }}</em>
          </div>
        </div>
      </div>
      <div class="mom-form-grid" style="margin-top: 14px;">
        <label class="mom-field">
          <span>点检结论</span>
          <select v-model="form.result" aria-label="点检结论">
            <option value="OK">全部正常</option>
            <option value="NG">发现异常</option>
          </select>
        </label>
        <label class="mom-field">
          <span>执行人</span>
          <input v-model="form.operator" type="text" placeholder="默认责任人" />
        </label>
        <label class="mom-field mom-field-full">
          <span>执行说明</span>
          <textarea v-model="form.remark" rows="3" placeholder="记录实测值、更换备件或异常现象"></textarea>
        </label>
      </div>
      <p v-if="form.result === 'NG'" class="mom-form-hint">
        选择「发现异常」将自动生成维修工单，设备状态置为故障，需在「维修工单」中处理闭环。
      </p>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="editing = null">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busy" @click="submit">
          {{ busy ? '提交中…' : '提交点检结果' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
