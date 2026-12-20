<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import { MOM_PERMISSIONS, MPS_STATUSES, PRIORITIES } from '../../constants'
import { missingPermissionNotes, mpsActionStates } from '../../permissions'
import { addDays, dateText, integer, today } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, draft: 0, confirmed: 0, closed: 0, plannedQty: 0, confirmedQty: 0 })
const filters = reactive({ keyword: '', status: '', period: '' })
const dialog = ref('')
const editingRow = ref(null)
const submitting = ref(false)
const formError = ref('')
const form = reactive({
  materialCode: '',
  materialName: '',
  unit: '台',
  period: '2026-12',
  demandDate: addDays(today(), 5),
  quantity: 100,
  priority: 'MEDIUM',
  remark: ''
})

const actions = computed(() => mpsActionStates({}, { permissionSet: props.permissionSet }))
const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.PLAN_WRITE]))
const periods = computed(() => [...new Set(state.items.map(item => item.period))].sort())

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.mpsList({
      keyword: filters.keyword.trim(),
      status: filters.status,
      period: filters.period,
      page: 1,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || 'MPS 主计划加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

function resetForm() {
  form.materialCode = ''
  form.materialName = ''
  form.unit = '台'
  form.period = '2026-12'
  form.demandDate = addDays(today(), 5)
  form.quantity = 100
  form.priority = 'MEDIUM'
  form.remark = ''
  formError.value = ''
}

function openCreate() {
  if (!actions.value.create.visible) {
    showToast('缺少主计划维护权限 mom:plan:write')
    return
  }
  resetForm()
  dialog.value = 'create'
}

function openEdit(row) {
  const action = mpsActionStates(row, { permissionSet: props.permissionSet }).edit
  if (!action.allowed) {
    showToast(action.reason || '当前状态不可编辑')
    return
  }
  editingRow.value = row
  form.quantity = row.quantity
  form.demandDate = row.demandDate
  form.priority = row.priority
  form.remark = row.remark
  formError.value = ''
  dialog.value = 'edit'
}

async function submitCreate() {
  if (!form.materialCode.trim() || !form.materialName.trim()) {
    formError.value = '请填写物料编码与名称'
    return
  }
  if (!(Number(form.quantity) > 0)) {
    formError.value = '计划数量必须大于 0'
    return
  }
  submitting.value = true
  try {
    const created = await client.value.createMps({ ...form })
    dialog.value = ''
    showToast(`${created.mpsNo} 已创建（草稿）`)
    await load()
  } catch (error) {
    formError.value = error.message || '计划创建失败'
  } finally {
    submitting.value = false
  }
}

async function submitEdit() {
  if (!(Number(form.quantity) > 0)) {
    formError.value = '计划数量必须大于 0'
    return
  }
  submitting.value = true
  try {
    await client.value.updateMps(editingRow.value.id, {
      quantity: Number(form.quantity),
      demandDate: form.demandDate,
      priority: form.priority,
      remark: form.remark
    })
    dialog.value = ''
    showToast(`${editingRow.value.mpsNo} 已更新`)
    await load()
  } catch (error) {
    formError.value = error.message || '计划更新失败'
  } finally {
    submitting.value = false
  }
}

async function confirmRow(row) {
  const action = mpsActionStates(row, { permissionSet: props.permissionSet }).confirm
  if (!action.allowed) {
    showToast(action.reason || '当前状态不可确认')
    return
  }
  try {
    await client.value.confirmMps(row.id)
    showToast(`${row.mpsNo} 已确认，可参与 MRP 运算`)
    await load()
  } catch (error) {
    showToast(error.message || '确认失败')
  }
}

function onKeywordInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}
let searchTimer = null

function resetFilters() {
  filters.keyword = ''
  filters.status = ''
  filters.period = ''
  load()
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索 MPS</span>
          <input
            v-model="filters.keyword"
            type="search"
            placeholder="搜索计划号、物料或计划员"
            @input="onKeywordInput"
          />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按 MPS 状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in MPS_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>期间</span>
          <select v-model="filters.period" aria-label="按计划期间筛选" @change="load">
            <option value="">全部期间</option>
            <option v-for="period in periods" :key="period" :value="period">{{ period }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button v-if="actions.create.visible" class="mom-btn small primary" type="button" @click="openCreate">
          新建 MPS
        </button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>计划行</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>覆盖 {{ periods.length }} 个计划期间</em>
      </div>
      <div class="mom-metric">
        <span>已确认</span>
        <strong class="is-ok">{{ integer(summary.confirmed) }}</strong>
        <em>参与 MRP 净需求计算</em>
      </div>
      <div class="mom-metric">
        <span>草稿 / 关闭</span>
        <strong>{{ integer(summary.draft) }} / {{ integer(summary.closed) }}</strong>
        <em>草稿确认后进入运算范围</em>
      </div>
      <div class="mom-metric">
        <span>计划总量</span>
        <strong>{{ integer(summary.plannedQty) }}</strong>
        <em>已确认 {{ integer(summary.confirmedQty) }}</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载 MPS 主计划…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="MPS 主计划加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的主计划"
      description="调整筛选条件，或新建 MPS 计划行后确认。"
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
              <th>MPS 计划号</th>
              <th>物料</th>
              <th>期间</th>
              <th>需求日期</th>
              <th>计划数量</th>
              <th>优先级</th>
              <th>状态</th>
              <th class="mom-hide-sm">计划员</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id">
              <td><code class="mom-cell-no">{{ row.mpsNo }}</code></td>
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ row.materialCode }}</code>
                  <span class="mom-cell-sub">{{ row.materialName }}</span>
                </div>
              </td>
              <td class="mom-num">{{ row.period }}</td>
              <td class="mom-num">{{ dateText(row.demandDate) }}</td>
              <td class="mom-num">{{ integer(row.quantity) }} {{ row.unit }}</td>
              <td><StatusBadge kind="priority" :value="row.priority" /></td>
              <td><StatusBadge kind="mps" :value="row.status" /></td>
              <td class="mom-hide-sm">{{ row.planner }}</td>
              <td class="mom-col-actions">
                <button
                  v-if="mpsActionStates(row, { permissionSet }).edit.visible"
                  class="mom-link"
                  type="button"
                  :disabled="!mpsActionStates(row, { permissionSet }).edit.allowed"
                  :title="mpsActionStates(row, { permissionSet }).edit.reason"
                  @click="openEdit(row)"
                >
                  编辑
                </button>
                <button
                  v-if="mpsActionStates(row, { permissionSet }).confirm.visible && row.status === 'DRAFT'"
                  class="mom-link"
                  type="button"
                  @click="confirmRow(row)"
                >
                  确认
                </button>
                <span
                  v-if="!mpsActionStates(row, { permissionSet }).edit.visible"
                  class="mom-muted"
                >只读</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 条计划行，草稿确认后进入 MRP 运算范围</span>
        <span class="mom-muted">维护需 <code>mom:plan:write</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="主计划维护入口已按权限收起"
      description="当前角色可查看 MPS；新建、编辑与确认需要以下授权："
    />

    <ModalShell
      v-if="dialog === 'create'"
      title="新建 MPS 主计划"
      subtitle="创建后为草稿状态，确认后参与 MRP 净需求计算"
      width="640px"
      @close="dialog = ''"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>物料编码</span>
          <input v-model="form.materialCode" type="text" placeholder="FG-FLM-200" />
        </label>
        <label class="mom-field">
          <span>物料名称</span>
          <input v-model="form.materialName" type="text" placeholder="智能计量终端 FLM-200" />
        </label>
        <label class="mom-field">
          <span>单位</span>
          <input v-model="form.unit" type="text" placeholder="台" />
        </label>
        <label class="mom-field">
          <span>计划期间</span>
          <input v-model="form.period" type="month" />
        </label>
        <label class="mom-field">
          <span>需求日期</span>
          <input v-model="form.demandDate" type="date" />
        </label>
        <label class="mom-field">
          <span>计划数量</span>
          <input v-model.number="form.quantity" type="number" min="1" step="1" />
        </label>
        <label class="mom-field">
          <span>优先级</span>
          <select v-model="form.priority">
            <option v-for="item in PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field mom-field-full">
          <span>备注</span>
          <input v-model="form.remark" type="text" maxlength="120" placeholder="订单来源、交付要求等" />
        </label>
      </div>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="dialog = ''">取消</button>
        <button class="mom-btn primary" type="button" :disabled="submitting" @click="submitCreate">
          {{ submitting ? '创建中…' : '创建草稿' }}
        </button>
      </template>
    </ModalShell>

    <ModalShell
      v-if="dialog === 'edit'"
      :title="`编辑 ${editingRow?.mpsNo || ''}`"
      :subtitle="`${editingRow?.materialCode || ''} · ${editingRow?.materialName || ''}`"
      width="560px"
      @close="dialog = ''"
    >
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>计划数量</span>
          <input v-model.number="form.quantity" type="number" min="1" step="1" />
        </label>
        <label class="mom-field">
          <span>需求日期</span>
          <input v-model="form.demandDate" type="date" />
        </label>
        <label class="mom-field">
          <span>优先级</span>
          <select v-model="form.priority">
            <option v-for="item in PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field mom-field-full">
          <span>备注</span>
          <input v-model="form.remark" type="text" maxlength="120" />
        </label>
      </div>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="dialog = ''">取消</button>
        <button class="mom-btn primary" type="button" :disabled="submitting" @click="submitEdit">
          {{ submitting ? '保存中…' : '保存' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
