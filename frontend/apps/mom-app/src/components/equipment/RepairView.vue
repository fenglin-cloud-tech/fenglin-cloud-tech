<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import { MOM_PERMISSIONS, REPAIR_LEVELS, REPAIR_STATUSES } from '../../constants'
import { equipmentActionStates, missingPermissionNotes } from '../../permissions'
import { integer, timeText } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, open: 0, processing: 0, waitingParts: 0, done: 0, downMinutes: 0 })
const filters = reactive({ keyword: '', status: '', level: '' })
const assets = reactive({ items: [] })
const creating = ref(false)
const closing = ref(null)
const busy = ref(false)
const formError = ref('')
const createForm = reactive({
  equipmentCode: '', faultType: '', level: 'NORMAL', description: '', assignee: ''
})
const closeForm = reactive({ solution: '', downMinutes: 0, assignee: '' })

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.EQUIPMENT_WRITE]))
const createAction = computed(() =>
  equipmentActionStates({}, { permissionSet: props.permissionSet }).createRepair)

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.repairOrders({
      keyword: filters.keyword.trim(),
      status: filters.status,
      level: filters.level,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '维修工单加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

async function loadAssets() {
  try {
    const data = await client.value.equipmentAssets({})
    assets.items = data.items || []
  } catch {
    assets.items = []
  }
}

function openCreate() {
  if (!createAction.value.visible) {
    showToast(createAction.value.reason || '缺少设备报修权限')
    return
  }
  Object.assign(createForm, {
    equipmentCode: assets.items[0]?.code || '',
    faultType: '',
    level: 'NORMAL',
    description: '',
    assignee: '设备维修组'
  })
  formError.value = ''
  creating.value = true
}

async function submitCreate() {
  if (!createForm.equipmentCode) {
    formError.value = '请选择报修设备'
    return
  }
  if (!createForm.description.trim()) {
    formError.value = '请填写故障描述'
    return
  }
  busy.value = true
  try {
    await client.value.createRepair({ ...createForm })
    showToast('维修工单已创建，设备状态置为故障')
    creating.value = false
    await Promise.all([load(), loadAssets()])
  } catch (error) {
    formError.value = error.message || '报修失败'
  } finally {
    busy.value = false
  }
}

function openClose(row) {
  const action = equipmentActionStates(row, { permissionSet: props.permissionSet }).closeRepair
  if (!action.allowed) {
    showToast(action.reason || '当前工单不可完工')
    return
  }
  closing.value = row
  closeForm.solution = row.solution || ''
  closeForm.downMinutes = row.downMinutes || 0
  closeForm.assignee = row.assignee || ''
  formError.value = ''
}

async function submitClose() {
  if (!closeForm.solution.trim()) {
    formError.value = '请填写维修处理说明'
    return
  }
  busy.value = true
  try {
    await client.value.closeRepair(closing.value.id, { ...closeForm })
    showToast(`${closing.value.repairNo} 已完工，设备恢复运行`)
    closing.value = null
    await Promise.all([load(), loadAssets()])
  } catch (error) {
    formError.value = error.message || '完工提交失败'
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
  filters.level = ''
  load()
}

onMounted(() => {
  load()
  loadAssets()
})
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索维修工单</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索维修单、设备或故障描述" @input="onKeywordInput" />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按维修状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in REPAIR_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>级别</span>
          <select v-model="filters.level" aria-label="按维修级别筛选" @change="load">
            <option value="">全部级别</option>
            <option v-for="item in REPAIR_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button v-if="createAction.visible" class="mom-btn small primary" type="button" @click="openCreate">报修</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>维修工单</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>累计停机 {{ integer(summary.downMinutes) }} 分钟</em>
      </div>
      <div class="mom-metric">
        <span>待受理</span>
        <strong class="is-danger">{{ integer(summary.open) }}</strong>
        <em>需尽快指派维修人员</em>
      </div>
      <div class="mom-metric">
        <span>维修中 / 待备件</span>
        <strong>{{ integer(summary.processing) }} / {{ integer(summary.waitingParts) }}</strong>
        <em>待备件需联动备件领用</em>
      </div>
      <div class="mom-metric">
        <span>已完工</span>
        <strong class="is-ok">{{ integer(summary.done) }}</strong>
        <em>完工后设备恢复运行</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载维修工单…" />
    <StatusState v-else-if="state.error" state="error" title="维修工单加载失败" :description="state.error" @retry="load" />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的维修工单"
      description="调整筛选条件，或点击「报修」新建维修工单。"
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
              <th>维修单</th>
              <th>设备</th>
              <th>故障类型</th>
              <th>故障描述</th>
              <th>级别</th>
              <th>报修</th>
              <th class="mom-hide-sm">维修人</th>
              <th>停机</th>
              <th>状态</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id">
              <td><code class="mom-cell-no">{{ row.repairNo }}</code></td>
              <td>
                <div class="mom-cell-title">
                  <span>{{ row.equipmentName }}</span>
                  <code class="mom-cell-no">{{ row.equipmentCode }}</code>
                </div>
              </td>
              <td class="mom-muted">{{ row.faultType }}</td>
              <td style="max-width: 280px;">{{ row.description }}</td>
              <td><StatusBadge kind="repairLevel" :value="row.level" /></td>
              <td class="mom-muted">
                <div class="mom-cell-title">
                  <span>{{ timeText(row.reportedAt) }}</span>
                  <span class="mom-cell-sub">{{ row.reportedBy }}</span>
                </div>
              </td>
              <td class="mom-hide-sm">{{ row.assignee }}</td>
              <td class="mom-num">{{ integer(row.downMinutes) }} min</td>
              <td><StatusBadge kind="repair" :value="row.status" /></td>
              <td class="mom-col-actions">
                <button
                  v-if="equipmentActionStates(row, { permissionSet }).closeRepair.visible"
                  class="mom-link"
                  type="button"
                  :disabled="!equipmentActionStates(row, { permissionSet }).closeRepair.allowed"
                  :title="equipmentActionStates(row, { permissionSet }).closeRepair.allowed ? '填写维修处理并完工' : equipmentActionStates(row, { permissionSet }).closeRepair.reason"
                  @click="openClose(row)"
                >
                  {{ row.status === 'DONE' ? '查看' : '完工' }}
                </button>
                <span v-else class="mom-muted">只读</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 张维修工单，完工后设备状态自动恢复为运行</span>
        <span class="mom-muted">报修与完工需 <code>mom:equipment:write</code></span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="报修与完工入口已按权限收起"
      description="当前角色可查看维修工单；报修与完工需要以下授权："
    />

    <ModalShell v-if="creating" title="设备报修" subtitle="创建维修工单并通知设备维修组" width="600px" @close="creating = false">
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>设备</span>
          <select v-model="createForm.equipmentCode" aria-label="选择报修设备">
            <option value="">请选择设备</option>
            <option v-for="item in assets.items" :key="item.code" :value="item.code">
              {{ item.code }} · {{ item.name }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>故障类型</span>
          <input v-model="createForm.faultType" type="text" placeholder="如 温控异常 / 抛料异常" />
        </label>
        <label class="mom-field">
          <span>级别</span>
          <select v-model="createForm.level" aria-label="维修级别">
            <option v-for="item in REPAIR_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>指派</span>
          <input v-model="createForm.assignee" type="text" placeholder="默认设备维修组" />
        </label>
        <label class="mom-field mom-field-full">
          <span>故障描述</span>
          <textarea v-model="createForm.description" rows="3" placeholder="描述故障现象、影响与已采取的临时措施"></textarea>
        </label>
      </div>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="creating = false">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busy" @click="submitCreate">
          {{ busy ? '提交中…' : '提交报修' }}
        </button>
      </template>
    </ModalShell>

    <ModalShell
      v-if="closing"
      :title="closing.status === 'DONE' ? '维修记录' : '维修完工'"
      :subtitle="`${closing.repairNo} · ${closing.equipmentName}`"
      width="560px"
      @close="closing = null"
    >
      <p class="mom-muted" style="margin-top: 0;">{{ closing.description }}</p>
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>维修人</span>
          <input v-model="closeForm.assignee" type="text" />
        </label>
        <label class="mom-field">
          <span>停机时长（分钟）</span>
          <input v-model="closeForm.downMinutes" type="number" min="0" />
        </label>
        <label class="mom-field mom-field-full">
          <span>维修处理</span>
          <textarea v-model="closeForm.solution" rows="3" placeholder="填写根因、更换备件与验证结果" :disabled="closing.status === 'DONE'"></textarea>
        </label>
      </div>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="closing = null">关闭</button>
        <button
          v-if="closing.status !== 'DONE'"
          class="mom-btn primary"
          type="button"
          :disabled="busy"
          @click="submitClose"
        >
          {{ busy ? '提交中…' : '确认完工' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
