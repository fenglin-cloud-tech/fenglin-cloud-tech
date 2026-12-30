<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import ModalShell from '../ModalShell.vue'
import {
  ANDON_LEVELS,
  ANDON_STATUSES,
  ANDON_TYPES,
  MOM_PERMISSIONS,
  WORK_CENTER_LABELS
} from '../../constants'
import { andonActionStates, executionActionStates, missingPermissionNotes } from '../../permissions'
import { integer, timeText } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({ total: 0, open: 0, ack: 0, closed: 0, high: 0, avgResponseMinutes: 0 })
const filters = reactive({ keyword: '', status: '', type: '' })
const creating = ref(false)
const resolving = ref(null)
const busyId = ref('')
const formError = ref('')
const form = reactive({
  type: 'EQUIPMENT',
  level: 'MEDIUM',
  workCenterCode: 'WC-SMT-01',
  equipmentName: '',
  orderNo: '',
  description: ''
})
const resolution = reactive({ text: '' })

const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.EXEC_WRITE]))
const raiseAction = computed(() => executionActionStates({}, { permissionSet: props.permissionSet }).andon)
const workCenters = Object.entries(WORK_CENTER_LABELS).map(([value, label]) => ({ value, label }))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.andons({
      keyword: filters.keyword.trim(),
      status: filters.status,
      type: filters.type,
      size: 100
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '安灯异常加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

function openCreate() {
  if (!raiseAction.value.visible) {
    showToast(raiseAction.value.reason || '缺少安灯上报权限')
    return
  }
  form.type = 'EQUIPMENT'
  form.level = 'MEDIUM'
  form.workCenterCode = 'WC-SMT-01'
  form.equipmentName = ''
  form.orderNo = ''
  form.description = ''
  formError.value = ''
  creating.value = true
}

async function submitCreate() {
  if (!form.description.trim()) {
    formError.value = '请填写异常描述'
    return
  }
  const center = WORK_CENTER_LABELS[form.workCenterCode] || form.workCenterCode
  busyId.value = 'create'
  try {
    await client.value.raiseAndon({
      ...form,
      workCenterName: center
    })
    showToast('安灯异常已上报，等待责任班组响应')
    creating.value = false
    await load()
  } catch (error) {
    formError.value = error.message || '安灯上报失败'
  } finally {
    busyId.value = ''
  }
}

async function ack(row) {
  const action = andonActionStates(row, { permissionSet: props.permissionSet }).ack
  if (!action.allowed) {
    showToast(action.reason || '当前异常不可响应')
    return
  }
  busyId.value = row.id
  try {
    await client.value.ackAndon(row.id)
    showToast(`${row.andonNo} 已响应，处理人：当前用户`)
    await load()
  } catch (error) {
    showToast(error.message || '响应失败')
  } finally {
    busyId.value = ''
  }
}

function openResolve(row) {
  const action = andonActionStates(row, { permissionSet: props.permissionSet }).close
  if (!action.allowed) {
    showToast(action.reason || '当前异常不可关闭')
    return
  }
  resolving.value = row
  resolution.text = ''
  formError.value = ''
}

async function submitResolve() {
  if (!resolution.text.trim()) {
    formError.value = '请填写处理结果'
    return
  }
  busyId.value = resolving.value.id
  try {
    await client.value.resolveAndon(resolving.value.id, { resolution: resolution.text })
    showToast(`${resolving.value.andonNo} 已关闭`)
    resolving.value = null
    await load()
  } catch (error) {
    formError.value = error.message || '关闭失败'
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
          <span class="mom-sr-only">搜索安灯异常</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索安灯号、工作中心或描述" @input="onKeywordInput" />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按安灯状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in ANDON_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>类型</span>
          <select v-model="filters.type" aria-label="按异常类型筛选" @change="load">
            <option value="">全部类型</option>
            <option v-for="item in ANDON_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button
          v-if="raiseAction.visible"
          class="mom-btn small primary"
          type="button"
          :title="raiseAction.allowed ? '上报安灯异常' : raiseAction.reason"
          @click="openCreate"
        >
          上报异常
        </button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>待响应</span>
        <strong class="is-danger">{{ integer(summary.open) }}</strong>
        <em>一级异常 {{ integer(summary.high) }} 条</em>
      </div>
      <div class="mom-metric">
        <span>处理中</span>
        <strong class="is-warn">{{ integer(summary.ack) }}</strong>
        <em>已响应，等待处理结果</em>
      </div>
      <div class="mom-metric">
        <span>平均响应</span>
        <strong>{{ integer(summary.avgResponseMinutes) }} 分</strong>
        <em>目标 ≤ 10 分钟</em>
      </div>
      <div class="mom-metric">
        <span>累计异常</span>
        <strong>{{ integer(summary.total) }}</strong>
        <em>已关闭 {{ integer(summary.closed) }} 条</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载安灯异常…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="安灯异常加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有匹配的安灯异常"
      description="调整筛选条件，或上报新的异常。"
    >
      <template #action>
        <button class="mom-btn" type="button" @click="resetFilters">清空筛选</button>
      </template>
    </StatusState>

    <div v-else class="mom-andon-grid">
      <article v-for="row in state.items" :key="row.id" class="mom-andon-card" :class="`is-${row.level.toLowerCase()}`">
        <header>
          <div class="mom-inline-meta">
            <StatusBadge kind="andonType" :value="row.type" />
            <StatusBadge kind="andonLevel" :value="row.level" />
            <StatusBadge kind="andon" :value="row.status" />
          </div>
          <code class="mom-cell-no">{{ row.andonNo }}</code>
        </header>
        <p class="mom-andon-desc">{{ row.description }}</p>
        <div class="mom-andon-meta">
          <span>{{ row.workCenterName }}</span>
          <span v-if="row.equipmentName">{{ row.equipmentName }}</span>
          <span v-if="row.orderNo">{{ row.orderNo }}</span>
        </div>
        <div class="mom-andon-times">
          <span>上报 {{ timeText(row.raisedAt) }} · {{ row.raisedBy }}</span>
          <span v-if="row.ackAt">响应 {{ timeText(row.ackAt) }} · {{ row.ackBy }}</span>
          <span v-if="row.resolvedAt">关闭 {{ timeText(row.resolvedAt) }} · {{ row.resolvedBy }}</span>
        </div>
        <p v-if="row.resolution" class="mom-andon-resolution">{{ row.resolution }}</p>
        <footer>
          <span v-if="row.responseMinutes !== null" class="mom-muted">响应 {{ row.responseMinutes }} 分钟</span>
          <span v-else class="mom-danger-text">待响应</span>
          <div>
            <button
              v-if="andonActionStates(row, { permissionSet }).ack.visible"
              class="mom-link"
              type="button"
              :disabled="!andonActionStates(row, { permissionSet }).ack.allowed || busyId === row.id"
              :title="andonActionStates(row, { permissionSet }).ack.allowed ? '响应异常' : andonActionStates(row, { permissionSet }).ack.reason"
              @click="ack(row)"
            >
              响应
            </button>
            <button
              v-if="andonActionStates(row, { permissionSet }).close.visible"
              class="mom-link"
              type="button"
              :disabled="!andonActionStates(row, { permissionSet }).close.allowed"
              :title="andonActionStates(row, { permissionSet }).close.allowed ? '关闭异常并填写处理结果' : andonActionStates(row, { permissionSet }).close.reason"
              @click="openResolve(row)"
            >
              关闭
            </button>
          </div>
        </footer>
      </article>
    </div>

    <PermissionNote
      :notes="notes"
      title="安灯上报与处理入口已按权限收起"
      description="当前角色可查看异常看板；上报、响应与关闭需要以下授权："
    />

    <ModalShell v-if="creating" title="上报安灯异常" subtitle="异常将实时推送至车间看板与责任班组" width="600px" @close="creating = false">
      <div class="mom-form-grid">
        <label class="mom-field">
          <span>异常类型</span>
          <select v-model="form.type" aria-label="异常类型">
            <option v-for="item in ANDON_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>异常等级</span>
          <select v-model="form.level" aria-label="异常等级">
            <option v-for="item in ANDON_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>工作中心</span>
          <select v-model="form.workCenterCode" aria-label="工作中心">
            <option v-for="item in workCenters" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>关联工单</span>
          <input v-model="form.orderNo" type="text" placeholder="如 WO-2026-1182" />
        </label>
        <label class="mom-field mom-field-full">
          <span>设备（可选）</span>
          <input v-model="form.equipmentName" type="text" placeholder="如 EQ-SMT-01 高速贴片机" />
        </label>
        <label class="mom-field mom-field-full">
          <span>异常描述</span>
          <textarea v-model="form.description" rows="3" placeholder="描述异常现象、影响范围与已采取的临时措施"></textarea>
        </label>
      </div>
      <p class="mom-form-hint">一级异常会触发停线提示；提交后可在卡片上响应与关闭，处理结果进入停机与 OEE 分析。</p>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="creating = false">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busyId === 'create'" @click="submitCreate">
          {{ busyId === 'create' ? '上报中…' : '提交上报' }}
        </button>
      </template>
    </ModalShell>

    <ModalShell
      v-if="resolving"
      title="关闭安灯异常"
      :subtitle="`${resolving.andonNo} · ${resolving.workCenterName}`"
      width="540px"
      @close="resolving = null"
    >
      <p class="mom-muted" style="margin-top: 0;">{{ resolving.description }}</p>
      <label class="mom-field mom-field-full" style="display: flex; flex-direction: column; gap: 5px;">
        <span>处理结果</span>
        <textarea v-model="resolution.text" rows="3" placeholder="填写根因、处理动作与验证结果"></textarea>
      </label>
      <p v-if="formError" class="mom-form-error">{{ formError }}</p>
      <template #footer>
        <button class="mom-btn" type="button" @click="resolving = null">取消</button>
        <button class="mom-btn primary" type="button" :disabled="busyId === resolving.id" @click="submitResolve">
          {{ busyId === resolving.id ? '关闭中…' : '确认关闭' }}
        </button>
      </template>
    </ModalShell>
  </section>
</template>
