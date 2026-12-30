<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { MOM_PERMISSIONS, WORK_ORDER_STATUSES } from '../../constants'
import { missingPermissionNotes, workOrderActionStates } from '../../permissions'
import { dateText, integer, timeText } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, planned: 0, released: 0, inProgress: 0, done: 0, pendingRelease: 0 })
const filters = reactive({ keyword: '', status: '' })
const busyId = ref('')

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.PLAN_WRITE]))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.workOrders({
      keyword: filters.keyword.trim(),
      status: filters.status,
      page: 1,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '工单列表加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

function actionOf(row) {
  return workOrderActionStates(row, { permissionSet: props.permissionSet }).release
}

async function release(row) {
  const action = actionOf(row)
  if (!action.allowed || busyId.value) {
    if (!action.allowed) {
      showToast(action.reason || '当前工单不可下达')
    }
    return
  }
  busyId.value = row.id
  try {
    await client.value.releaseWorkOrder(row.id)
    showToast(`${row.orderNo} 已下达至 ${row.workCenterName}`)
    await load()
  } catch (error) {
    showToast(error.message || '工单下达失败')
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
  load()
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索工单</span>
          <input
            v-model="filters.keyword"
            type="search"
            placeholder="搜索工单号、物料或工作中心"
            @input="onKeywordInput"
          />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按工单状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in WORK_ORDER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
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
        <span>工单总数</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>来自 MPS + APS 排程</em>
      </div>
      <div class="mom-metric">
        <span>待下达</span>
        <strong class="is-warn">{{ integer(summary.pendingRelease) }}</strong>
        <em>需 <code>mom:plan:write</code></em>
      </div>
      <div class="mom-metric">
        <span>已下达 / 生产中</span>
        <strong>{{ integer(summary.released) }} / {{ integer(summary.inProgress) }}</strong>
        <em>已推送至车间执行</em>
      </div>
      <div class="mom-metric">
        <span>已完工</span>
        <strong class="is-ok">{{ integer(summary.done) }}</strong>
        <em>仅保留追溯</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载工单下达列表…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="工单列表加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的工单"
      description="调整筛选条件；工单由 MPS 确认与 APS 排程生成。"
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
              <th>工单号</th>
              <th>物料</th>
              <th>数量</th>
              <th>工作中心</th>
              <th>计划开始</th>
              <th>计划结束</th>
              <th class="mom-hide-md">来源 MPS</th>
              <th>状态</th>
              <th class="mom-hide-sm">下达信息</th>
              <th class="mom-col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id">
              <td><code class="mom-cell-no">{{ row.orderNo }}</code></td>
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ row.materialCode }}</code>
                  <span class="mom-cell-sub">{{ row.materialName }}</span>
                </div>
              </td>
              <td class="mom-num">{{ integer(row.qty) }} {{ row.unit }}</td>
              <td>
                <div class="mom-cell-title">
                  <span>{{ row.workCenterName }}</span>
                  <code class="mom-cell-no">{{ row.workCenterCode }}</code>
                </div>
              </td>
              <td class="mom-num">{{ dateText(row.planStart) }}</td>
              <td class="mom-num">{{ dateText(row.planEnd) }}</td>
              <td class="mom-hide-md mom-muted">{{ row.sourceMpsNo }}</td>
              <td><StatusBadge kind="wo" :value="row.status" /></td>
              <td class="mom-hide-sm">
                <div v-if="row.releasedAt" class="mom-cell-title">
                  <span>{{ timeText(row.releasedAt) }}</span>
                  <span class="mom-cell-sub">{{ row.releasedBy }}</span>
                </div>
                <span v-else class="mom-muted">—</span>
              </td>
              <td class="mom-col-actions">
                <button
                  v-if="actionOf(row).visible"
                  class="mom-link"
                  type="button"
                  :disabled="!actionOf(row).allowed || busyId === row.id"
                  :title="actionOf(row).allowed ? '下达工单至车间' : actionOf(row).reason"
                  @click="release(row)"
                >
                  {{ busyId === row.id ? '下达中…' : '下达' }}
                </button>
                <span v-else class="mom-muted">只读</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>共 {{ integer(state.total) }} 张工单，下达后进入车间执行与报工</span>
        <span class="mom-muted">下达动作需 <code>mom:plan:write</code>，且仅计划状态可下达</span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="工单下达入口已按权限收起"
      description="当前角色可查看工单；下达动作需要以下授权："
    />
  </section>
</template>
