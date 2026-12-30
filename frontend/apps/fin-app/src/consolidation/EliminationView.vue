<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { eliminationActionState } from './actions'
import {
  ELIMINATION_STATUSES,
  ELIMINATION_TYPES,
  eliminationStatusMeta,
  eliminationTypeLabel
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ period: '2026-12', status: 'ALL' })
const periods = ref(['2026-10', '2026-11', '2026-12'])
const createOpen = ref(false)
const createError = ref('')
const creating = ref(false)
const form = ref(defaultForm())
const postTarget = ref(null)
const posting = ref(false)
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)
const can = computed(() => permission => {
  if (permission === 'fin:consolidation:write') return props.canWrite
  if (permission === 'fin:consolidation:run') return props.canApprove
  return false
})

function defaultForm() {
  return {
    type: 'INTERCOMPANY_AR_AP',
    debitAccount: '应付账款',
    creditAccount: '应收账款',
    amount: 1000000,
    entity: '集团合并',
    memo: ''
  }
}

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function stateOf(item) {
  return eliminationActionState(item, { can: can.value, userName: props.userName })
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.eliminations(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '抵消分录加载失败' }
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { period: '2026-12', status: 'ALL' }
  load()
}

function openCreate() {
  if (!props.canWrite) {
    showToast('缺少编制权限 fin:consolidation:write')
    return
  }
  form.value = defaultForm()
  createError.value = ''
  creating.value = false
  createOpen.value = true
}

async function save() {
  if (!(Number(form.value.amount) > 0)) {
    createError.value = '抵消金额必须大于 0'
    return
  }
  if (form.value.debitAccount === form.value.creditAccount) {
    createError.value = '借方与贷方科目不能相同'
    return
  }
  creating.value = true
  createError.value = ''
  try {
    const saved = await props.client.createElimination({ ...form.value, period: filters.value.period })
    createOpen.value = false
    showToast(`抵消分录 ${saved?.no || ''} 已保存为草稿`)
    await load()
    emit('changed', '')
  } catch (e) {
    createError.value = e.message || '抵消分录保存失败'
  } finally {
    creating.value = false
  }
}

function openPost(item) {
  const state = stateOf(item).post
  if (!state.visible || !state.allowed) {
    showToast(state.reason)
    return
  }
  postTarget.value = item
}

async function confirmPost() {
  const target = postTarget.value
  if (!target) {
    return
  }
  posting.value = true
  try {
    await props.client.postElimination(target.id)
    postTarget.value = null
    showToast(`抵消分录 ${target.no} 已过账`)
    await load()
    emit('changed', '')
  } catch (e) {
    showToast(e.message || '抵消分录过账失败')
  } finally {
    posting.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>合并期间</span>
          <select v-model="filters.period" aria-label="按期间筛选抵消分录">
            <option v-for="item in periods" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>分录状态</span>
          <select v-model="filters.status" aria-label="按状态筛选抵消分录">
            <option value="ALL">全部状态</option>
            <option v-for="item in ELIMINATION_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          草稿 <b>{{ list.summary.draft || 0 }}</b> 笔 · 已过账 <b>{{ list.summary.posted || 0 }}</b> 笔 · 已冲销 <b>{{ list.summary.reversed || 0 }}</b> 笔 · 抵消金额 <b>{{ money(list.summary.amount) }}</b>
        </div>
        <span class="fin-badge" :class="canApprove ? 'tone-ok' : 'tone-warn'">
          {{ canApprove ? '可过账抵消分录' : '不可过账（缺少 fin:consolidation:run）' }}
        </span>
        <button class="fin-btn primary" type="button" :disabled="!canWrite" :title="canWrite ? '' : '缺少 fin:consolidation:write 权限'" @click="openCreate">
          新增抵消分录
        </button>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">新增抵消分录已禁用：缺少 <code>fin:consolidation:write</code> 权限。</p>
      <p v-if="!canApprove" class="fin-perm-hint">过账入口已隐藏：缺少 <code>fin:consolidation:run</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载抵消分录…" />
      <StatusState v-else-if="list.error" state="error" title="抵消分录加载失败" :description="list.error" @retry="load" />
      <StatusState v-else-if="!hasItems" state="empty" title="没有符合条件的抵消分录" description="切换期间或状态后重新查询。" />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>分录编号 / 类型</th>
              <th>借贷科目</th>
              <th class="right">抵消金额</th>
              <th>范围</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span class="fin-cell-sub fin-muted">{{ eliminationTypeLabel(item.type) }}<template v-if="item.auto"> · 系统自动</template></span>
              </td>
              <td>
                <span class="fin-cell-main">借：{{ item.debitAccount }}</span>
                <span class="fin-cell-sub fin-muted">贷：{{ item.creditAccount }}</span>
              </td>
              <td class="right fin-num">{{ money(item.amount) }}</td>
              <td>
                <span class="fin-cell-main">{{ item.entity }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.createdBy }} · {{ item.memo }}</span>
              </td>
              <td>
                <StatusBadge :label="eliminationStatusMeta(item.status).label" :tone="eliminationStatusMeta(item.status).tone" />
              </td>
              <td class="right">
                <button
                  v-if="stateOf(item).post.visible"
                  class="fin-btn small"
                  type="button"
                  :disabled="!stateOf(item).post.allowed"
                  :title="stateOf(item).post.reason"
                  @click="openPost(item)"
                >
                  过账
                </button>
                <span v-else class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="createOpen" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="新增抵消分录">
        <div class="fin-modal-head">
          <div>
            <h3>新增抵消分录</h3>
            <p class="fin-modal-sub fin-muted">保存为草稿，经审批人过账后进入合并工作底稿。</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="createOpen = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field">
              <span>抵消类型</span>
              <select v-model="form.type">
                <option v-for="item in ELIMINATION_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>抵消金额</span>
              <input v-model.number="form.amount" type="number" min="0" step="10000" />
            </label>
            <label class="fin-field">
              <span>借方科目</span>
              <input v-model="form.debitAccount" type="text" placeholder="如：应付账款" />
            </label>
            <label class="fin-field">
              <span>贷方科目</span>
              <input v-model="form.creditAccount" type="text" placeholder="如：应收账款" />
            </label>
            <label class="fin-field">
              <span>合并范围</span>
              <input v-model="form.entity" type="text" placeholder="如：华东制造 / 集团本部" />
            </label>
            <label class="fin-field">
              <span>抵消说明</span>
              <input v-model="form.memo" type="text" placeholder="如：内部往来期末余额抵销" />
            </label>
          </div>
          <p v-if="createError" class="fin-form-error">{{ createError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="createOpen = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="creating" @click="save">
            {{ creating ? '保存中…' : '保存草稿' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="postTarget" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="过账抵消分录">
        <div class="fin-modal-head">
          <div>
            <h3>过账抵消分录</h3>
            <p class="fin-modal-sub fin-muted">
              {{ postTarget.no }} · 借 {{ postTarget.debitAccount }} / 贷 {{ postTarget.creditAccount }} · {{ money(postTarget.amount) }}
            </p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="postTarget = null">×</button>
        </div>
        <div class="fin-modal-body">
          <p class="fin-muted">过账后该分录进入合并工作底稿，并影响合并三表；编制人不可过账本人分录（审批分离）。</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="postTarget = null">取消</button>
          <button class="fin-btn primary" type="button" :disabled="posting" @click="confirmPost">
            {{ posting ? '过账中…' : '确认过账' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
