<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { travelRequestActionState } from './actions'
import {
  TRAVEL_LEVELS,
  TRAVEL_REQUEST_STATUSES,
  travelRequestStatusMeta
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ status: 'ALL', keyword: '' })
const createOpen = ref(false)
const createError = ref('')
const creating = ref(false)
const form = ref(defaultForm())
const review = ref({ open: false, mode: 'approve', target: null, comment: '', error: '', saving: false })
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)
const can = computed(() => permission => {
  if (permission === 'fin:travel:write') {
    return props.canWrite
  }
  if (permission === 'fin:travel:approve') {
    return props.canApprove
  }
  return false
})

function defaultForm() {
  return {
    applicant: '',
    department: '财务部',
    origin: '上海',
    destination: '',
    purpose: '',
    startDate: '2026-12-22',
    endDate: '2026-12-24',
    budget: 5000,
    level: 'P5',
    overStandard: false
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
  return travelRequestActionState(item, { can: can.value, userName: props.userName })
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.travelRequests(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '出差申请加载失败' }
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { status: 'ALL', keyword: '' }
  load()
}

function openCreate() {
  form.value = { ...defaultForm(), applicant: props.userName || '林清' }
  createError.value = ''
  creating.value = false
  createOpen.value = true
}

async function save(submit) {
  if (!form.value.destination) {
    createError.value = '请填写出差目的地'
    return
  }
  if (!form.value.startDate || !form.value.endDate || form.value.endDate < form.value.startDate) {
    createError.value = '请填写正确的出差起止日期'
    return
  }
  creating.value = true
  createError.value = ''
  try {
    const saved = await props.client.createTravelRequest({ ...form.value, submit })
    createOpen.value = false
    showToast(submit ? `出差申请 ${saved?.no || ''} 已提交审批` : `出差申请 ${saved?.no || ''} 已保存为草稿`)
    await load()
    emit('changed', '')
  } catch (e) {
    createError.value = e.message || '出差申请保存失败'
  } finally {
    creating.value = false
  }
}

async function submitRequest(item) {
  const state = stateOf(item).submit
  if (!state.allowed) {
    showToast(state.reason)
    return
  }
  try {
    await props.client.submitTravelRequest(item.id)
    showToast(`出差申请 ${item.no} 已提交审批`)
    await load()
    emit('changed', '')
  } catch (e) {
    showToast(e.message || '提交失败')
  }
}

function openReview(item, mode) {
  const state = stateOf(item)[mode]
  if (!state.visible || !state.allowed) {
    showToast(state.reason)
    return
  }
  review.value = { open: true, mode, target: item, comment: '', error: '', saving: false }
}

async function confirmReview() {
  const target = review.value.target
  if (!target) {
    return
  }
  if (review.value.mode === 'reject' && !review.value.comment.trim()) {
    review.value.error = '驳回必须填写审批意见'
    return
  }
  review.value.saving = true
  review.value.error = ''
  try {
    const body = { comment: review.value.comment }
    if (review.value.mode === 'approve') {
      await props.client.approveTravelRequest(target.id, body)
      showToast(`出差申请 ${target.no} 已审批通过`)
    } else {
      await props.client.rejectTravelRequest(target.id, body)
      showToast(`出差申请 ${target.no} 已驳回`)
    }
    review.value.open = false
    await load()
    emit('changed', '')
  } catch (e) {
    review.value.error = e.message || '审批失败'
  } finally {
    review.value.saving = false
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
          <span>申请状态</span>
          <select v-model="filters.status" aria-label="按申请状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in TRAVEL_REQUEST_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="text" placeholder="申请单号 / 申请人 / 目的地" aria-label="搜索出差申请" @keyup.enter="search" />
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          待审批 <b>{{ list.summary.pending || 0 }}</b> 单 · 已批准 <b>{{ list.summary.approved || 0 }}</b> 单 · 预算合计 <b>{{ money(list.summary.budget) }}</b>
        </div>
        <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
          {{ canWrite ? '可编制申请' : '只读（缺少 fin:travel:write）' }}
        </span>
        <button class="fin-btn primary" type="button" :disabled="!canWrite" :title="canWrite ? '' : '缺少 fin:travel:write 权限'" @click="openCreate">
          新建出差申请
        </button>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">新建出差申请已禁用：缺少 <code>fin:travel:write</code> 权限。</p>
      <p v-if="!canApprove" class="fin-perm-hint">审批 / 驳回入口已隐藏：缺少 <code>fin:travel:approve</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载出差申请…" />
      <StatusState v-else-if="list.error" state="error" title="出差申请加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="没有符合条件的出差申请"
        description="调整筛选条件，或新建出差申请发起审批。"
      />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>申请单号 / 申请人</th>
              <th>行程</th>
              <th>事由</th>
              <th class="right">预算</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.applicant }} · {{ item.department }} · {{ item.level }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.origin }} → {{ item.destination }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.startDate }} ~ {{ item.endDate }} · {{ item.days }} 天</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.purpose }}</span>
                <span v-if="item.overStandard" class="fin-cell-sub fin-danger-text">超差旅标准</span>
                <span v-else-if="item.comment" class="fin-cell-sub fin-muted">{{ item.comment }}</span>
              </td>
              <td class="right fin-num">{{ money(item.budget) }}</td>
              <td>
                <StatusBadge :label="travelRequestStatusMeta(item.status).label" :tone="travelRequestStatusMeta(item.status).tone" />
              </td>
              <td class="right">
                <button
                  v-if="stateOf(item).submit.visible"
                  class="fin-btn small"
                  type="button"
                  :disabled="!stateOf(item).submit.allowed"
                  :title="stateOf(item).submit.reason"
                  @click="submitRequest(item)"
                >
                  提交
                </button>
                <button
                  v-if="stateOf(item).approve.visible"
                  class="fin-btn small"
                  type="button"
                  :disabled="!stateOf(item).approve.allowed"
                  :title="stateOf(item).approve.reason"
                  @click="openReview(item, 'approve')"
                >
                  审批
                </button>
                <button
                  v-if="stateOf(item).reject.visible"
                  class="fin-btn small ghost"
                  type="button"
                  :disabled="!stateOf(item).reject.allowed"
                  :title="stateOf(item).reject.reason"
                  @click="openReview(item, 'reject')"
                >
                  驳回
                </button>
                <span v-if="!stateOf(item).submit.visible && !stateOf(item).approve.visible" class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="createOpen" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="新建出差申请">
        <div class="fin-modal-head">
          <div>
            <h3>新建出差申请</h3>
            <p class="fin-modal-sub fin-muted">提交后进入审批流；差旅标准按职级与城市类别自动校验。</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="createOpen = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field">
              <span>申请人</span>
              <input v-model="form.applicant" type="text" placeholder="申请人姓名" />
            </label>
            <label class="fin-field">
              <span>部门</span>
              <input v-model="form.department" type="text" placeholder="所属部门" />
            </label>
            <label class="fin-field">
              <span>出发地</span>
              <input v-model="form.origin" type="text" placeholder="出发城市" />
            </label>
            <label class="fin-field">
              <span>目的地</span>
              <input v-model="form.destination" type="text" placeholder="出差城市" />
            </label>
            <label class="fin-field">
              <span>开始日期</span>
              <input v-model="form.startDate" type="date" />
            </label>
            <label class="fin-field">
              <span>结束日期</span>
              <input v-model="form.endDate" type="date" />
            </label>
            <label class="fin-field">
              <span>预算金额（元）</span>
              <input v-model.number="form.budget" type="number" min="0" step="100" />
            </label>
            <label class="fin-field">
              <span>职级标准</span>
              <select v-model="form.level">
                <option v-for="item in TRAVEL_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field fin-field-wide">
              <span>出差事由</span>
              <input v-model="form.purpose" type="text" placeholder="如：客户现场实施与验收" />
            </label>
          </div>
          <p v-if="createError" class="fin-form-error">{{ createError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="createOpen = false">取消</button>
          <button class="fin-btn" type="button" :disabled="creating" @click="save(false)">保存草稿</button>
          <button class="fin-btn primary" type="button" :disabled="creating" @click="save(true)">
            {{ creating ? '提交中…' : '保存并提交审批' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="review.open" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" :aria-label="review.mode === 'approve' ? '审批出差申请' : '驳回出差申请'">
        <div class="fin-modal-head">
          <div>
            <h3>{{ review.mode === 'approve' ? '审批出差申请' : '驳回出差申请' }}</h3>
            <p class="fin-modal-sub fin-muted">
              {{ review.target?.no }} · {{ review.target?.applicant }} · {{ review.target?.destination }} · 预算 {{ money(review.target?.budget) }}
            </p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="review.open = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field fin-field-wide">
              <span>{{ review.mode === 'approve' ? '审批意见' : '驳回原因（必填）' }}</span>
              <input v-model="review.comment" type="text" :placeholder="review.mode === 'approve' ? '如：按标准执行，注意保留票据' : '如：机票超出职级标准'" />
            </label>
          </div>
          <p v-if="review.target?.overStandard" class="fin-form-error">该申请标记为超差旅标准，请核对后审批。</p>
          <p v-if="review.error" class="fin-form-error">{{ review.error }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="review.open = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="review.saving" @click="confirmReview">
            {{ review.saving ? '处理中…' : (review.mode === 'approve' ? '确认通过' : '确认驳回') }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
