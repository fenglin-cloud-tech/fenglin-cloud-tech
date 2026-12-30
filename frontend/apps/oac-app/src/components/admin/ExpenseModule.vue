<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import {
  EXPENSE_CATEGORIES,
  EXPENSE_CATEGORY_LABELS,
  EXPENSE_STATUSES,
  EXPENSE_STATUS_MAP
} from '../../constants'
import { todayISO } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  filters: { type: Object, default: () => ({ status: 'ALL', category: 'ALL', keyword: '' }) },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canApply: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false }
})

const emit = defineEmits(['search', 'retry', 'apply', 'review'])

const keyword = ref(props.filters.keyword || '')
const applyOpen = ref(false)
const reviewTarget = ref(null)
const reviewApproved = ref(true)
const reviewComment = ref('')
const formError = ref('')

const applyForm = reactive({
  category: 'OFFICE',
  amount: '',
  occurredAt: todayISO(),
  reason: '',
  note: ''
})

watch(() => props.filters, value => {
  keyword.value = value.keyword || ''
}, { deep: true })

const stats = computed(() => {
  const month = todayISO().slice(0, 7)
  const pending = props.items.filter(item => item.status === 'PENDING')
  return {
    pendingCount: pending.length,
    pendingAmount: pending.reduce((sum, item) => sum + item.amount, 0),
    approvedAmount: props.items
      .filter(item => item.status === 'APPROVED')
      .reduce((sum, item) => sum + item.amount, 0),
    monthCount: props.items.filter(item => String(item.occurredAt).startsWith(month)).length
  }
})

function statusOf(item) {
  return EXPENSE_STATUS_MAP[item.status] || EXPENSE_STATUS_MAP.PENDING
}

function categoryLabel(value) {
  return EXPENSE_CATEGORY_LABELS[value] || value || '其他'
}

function money(value) {
  return `¥${Number(value || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2 })}`
}

function submitSearch() {
  emit('search', { ...props.filters, keyword: keyword.value.trim() })
}

function changeStatus(event) {
  emit('search', { ...props.filters, status: event.target.value })
}

function changeCategory(event) {
  emit('search', { ...props.filters, category: event.target.value })
}

function openApply() {
  Object.assign(applyForm, {
    category: 'OFFICE',
    amount: '',
    occurredAt: todayISO(),
    reason: '',
    note: ''
  })
  formError.value = ''
  applyOpen.value = true
}

function submitApply() {
  const amount = Number(applyForm.amount)
  if (!Number.isFinite(amount) || amount <= 0) {
    formError.value = '申请金额需大于 0'
    return
  }
  if (!applyForm.reason.trim()) {
    formError.value = '请填写费用事由'
    return
  }
  formError.value = ''
  emit('apply', {
    category: applyForm.category,
    amount,
    occurredAt: applyForm.occurredAt,
    reason: applyForm.reason.trim(),
    note: applyForm.note.trim()
  })
  applyOpen.value = false
}

function openReview(item, approved) {
  reviewTarget.value = item
  reviewApproved.value = approved
  reviewComment.value = ''
  formError.value = ''
}

function submitReview() {
  if (!reviewApproved.value && !reviewComment.value.trim()) {
    formError.value = '驳回费用申请需填写审批意见'
    return
  }
  formError.value = ''
  emit('review', {
    id: reviewTarget.value.id,
    approved: reviewApproved.value,
    comment: reviewComment.value.trim()
  })
  reviewTarget.value = null
}
</script>

<template>
  <section class="oac-card oac-admin-panel" aria-label="行政费用申请">
    <header class="oac-admin-toolbar">
      <div class="oac-filters">
        <label class="oac-field">
          <span class="oac-field-label">状态</span>
          <select class="oac-select" :value="filters.status" aria-label="费用状态筛选" @change="changeStatus">
            <option v-for="item in EXPENSE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="oac-field">
          <span class="oac-field-label">类别</span>
          <select class="oac-select" :value="filters.category" aria-label="费用类别筛选" @change="changeCategory">
            <option v-for="item in EXPENSE_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="oac-field">
          <span class="oac-field-label">检索</span>
          <input
            v-model="keyword"
            class="oac-input"
            type="search"
            placeholder="费用单号、事由或申请人"
            aria-label="检索行政费用"
            @keyup.enter="submitSearch"
          />
        </label>
        <button class="oac-btn" type="button" @click="submitSearch">查询</button>
      </div>
      <div class="oac-toolbar-right">
        <button v-if="canApply" class="oac-btn primary" type="button" @click="openApply">申请费用</button>
        <span v-else class="oac-readonly-chip" title="缺少 oac:admin:write 权限">仅可查看，缺少 oac:admin:write</span>
      </div>
    </header>

    <div class="oac-admin-stats">
      <div class="oac-admin-stat is-warn">
        <span>待审批</span>
        <strong class="oac-num">{{ stats.pendingCount }}</strong>
      </div>
      <div class="oac-admin-stat is-brass">
        <span>待审批金额</span>
        <strong class="oac-num">{{ money(stats.pendingAmount) }}</strong>
      </div>
      <div class="oac-admin-stat is-ok">
        <span>已通过金额</span>
        <strong class="oac-num">{{ money(stats.approvedAmount) }}</strong>
      </div>
      <div class="oac-admin-stat">
        <span>本月发生</span>
        <strong class="oac-num">{{ stats.monthCount }}</strong>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载行政费用申请…" compact />
    <StatusState
      v-else-if="error"
      state="error"
      title="行政费用加载失败"
      :description="error"
      compact
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有匹配的行政费用"
      description="调整状态、类别或关键词筛选，或提交新的费用申请。"
      compact
    />
    <div v-else class="oac-admin-table-wrap">
      <table class="oac-table oac-admin-table">
        <thead>
          <tr>
            <th>费用单</th>
            <th>类别</th>
            <th>金额</th>
            <th>事由</th>
            <th>申请人</th>
            <th>发生日期</th>
            <th>状态</th>
            <th class="is-actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id">
            <td><strong class="oac-num">{{ item.code }}</strong></td>
            <td>{{ categoryLabel(item.category) }}</td>
            <td class="oac-num"><strong>{{ money(item.amount) }}</strong></td>
            <td>
              {{ item.reason }}
              <div v-if="item.note" class="oac-muted">{{ item.note }}</div>
            </td>
            <td>
              {{ item.applicant }}
              <div class="oac-muted">{{ item.department }}</div>
            </td>
            <td class="oac-num">{{ item.occurredAt }}</td>
            <td>
              <StatusBadge :label="statusOf(item).label" :tone="statusOf(item).tone" />
              <div v-if="item.comment" class="oac-muted">{{ item.comment }}</div>
            </td>
            <td class="is-actions">
              <template v-if="item.status === 'PENDING'">
                <button
                  class="oac-btn small primary"
                  type="button"
                  :disabled="!canApprove || actionLoading"
                  :title="canApprove ? '审批通过' : '缺少 oac:admin:approve 权限'"
                  @click="openReview(item, true)"
                >
                  通过
                </button>
                <button
                  class="oac-btn small ghost"
                  type="button"
                  :disabled="!canApprove || actionLoading"
                  @click="openReview(item, false)"
                >
                  驳回
                </button>
              </template>
              <span v-else class="oac-muted">{{ item.approver || '已办结' }}</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <p v-if="!canApprove" class="oac-hint">
      当前账号缺少 <code>oac:admin:approve</code>，费用审批按钮为禁用状态；申请入口需
      <code>oac:admin:write</code>。
    </p>
  </section>

  <div v-if="applyOpen" class="oac-modal-backdrop" role="presentation" @click.self="applyOpen = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="申请行政费用">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">ADMIN EXPENSE</span>
          <h2>申请行政费用</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="applyOpen = false">×</button>
      </header>
      <div class="oac-modal-body">
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">费用类别</span>
            <select v-model="applyForm.category" class="oac-select" aria-label="费用类别">
              <option
                v-for="item in EXPENSE_CATEGORIES.filter(entry => entry.value !== 'ALL')"
                :key="item.value"
                :value="item.value"
              >
                {{ item.label }}
              </option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">金额（元）*</span>
            <input v-model="applyForm.amount" class="oac-input" type="number" min="0.01" step="0.01" aria-label="费用金额" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">发生日期</span>
            <input v-model="applyForm.occurredAt" class="oac-input" type="date" aria-label="发生日期" />
          </label>
          <label class="oac-field full">
            <span class="oac-field-label">费用事由 *</span>
            <input v-model="applyForm.reason" class="oac-input" placeholder="如：年度供应商大会场地与设备租赁" aria-label="费用事由" />
          </label>
          <label class="oac-field full">
            <span class="oac-field-label">备注</span>
            <textarea v-model="applyForm.note" class="oac-textarea" rows="2" placeholder="预算科目、参与人数、发票情况" aria-label="费用备注"></textarea>
          </label>
        </div>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="applyOpen = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitApply">提交申请</button>
      </footer>
    </section>
  </div>

  <div v-if="reviewTarget" class="oac-modal-backdrop" role="presentation" @click.self="reviewTarget = null">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="费用审批">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">EXPENSE REVIEW</span>
          <h2>{{ reviewApproved ? '审批通过' : '驳回费用申请' }}</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="reviewTarget = null">×</button>
      </header>
      <div class="oac-modal-body">
        <p class="oac-muted">
          {{ reviewTarget.code }} · {{ reviewTarget.reason }} · {{ money(reviewTarget.amount) }}
        </p>
        <label class="oac-field full">
          <span class="oac-field-label">{{ reviewApproved ? '审批意见' : '驳回原因 *' }}</span>
          <textarea
            v-model="reviewComment"
            class="oac-textarea"
            rows="3"
            :placeholder="reviewApproved ? '可选，填写预算科目或注意事项。' : '说明超预算或材料不足等问题。'"
            aria-label="审批意见"
          ></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="reviewTarget = null">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitReview">
          {{ reviewApproved ? '确认通过' : '确认驳回' }}
        </button>
      </footer>
    </section>
  </div>
</template>
