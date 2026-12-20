<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import PermissionNote from '../PermissionNote.vue'
import ApprovalDialog from '../ApprovalDialog.vue'
import { PM_PERMISSIONS } from '../../constants'
import { currency, dateText } from '../../format'
import { missingPermissionNotes } from '../../permissions'

const props = defineProps({
  project: { type: Object, default: null },
  changes: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  saving: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['retry', 'create', 'approve'])

const dialog = reactive({ open: false, error: '' })
const form = reactive({
  title: '',
  reason: '',
  scopeImpact: '',
  budgetDelta: 0,
  scheduleDeltaDays: 0
})

const approvalTarget = ref(null)
const approvalSubmitting = ref(false)
const approvalError = ref('')

const pendingCount = computed(() => props.changes.filter(item => item.status === 'PENDING').length)
const approvedCount = computed(() => props.changes.filter(item => item.status === 'APPROVED').length)
const budgetImpact = computed(() => props.changes
  .filter(item => item.status === 'APPROVED')
  .reduce((total, item) => total + Number(item.budgetDelta || 0), 0))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  PM_PERMISSIONS.PROJECT_WRITE,
  PM_PERMISSIONS.PROJECT_APPROVE
]))

function openForm() {
  form.title = ''
  form.reason = ''
  form.scopeImpact = ''
  form.budgetDelta = 0
  form.scheduleDeltaDays = 0
  dialog.error = ''
  dialog.open = true
}

function submitForm() {
  if (!form.title.trim() || !form.reason.trim()) {
    dialog.error = '请填写变更标题与原因'
    return
  }
  emit('create', {
    ...form,
    title: form.title.trim(),
    reason: form.reason.trim(),
    budgetDelta: Number(form.budgetDelta || 0),
    scheduleDeltaDays: Number(form.scheduleDeltaDays || 0)
  })
  dialog.open = false
}

function openApproval(change) {
  approvalTarget.value = change
  approvalError.value = ''
}

function submitApproval(body) {
  approvalSubmitting.value = true
  approvalError.value = ''
  emit('approve', approvalTarget.value, body)
  approvalSubmitting.value = false
  approvalTarget.value = null
}
</script>

<template>
  <section>
    <div class="pm-stat-grid cols-4">
      <div class="pm-stat">
        <span class="pm-stat-label">待审批变更</span>
        <strong class="pm-stat-value">{{ pendingCount }}</strong>
        <div class="pm-stat-foot"><span>影响范围 / 预算 / 进度</span><span class="pm-warn-text">待决策</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已批准变更</span>
        <strong class="pm-stat-value">{{ approvedCount }}</strong>
        <div class="pm-stat-foot"><span>累计批准</span><span class="pm-ok-text">已纳入基线</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">批准预算影响</span>
        <strong class="pm-stat-value is-currency">{{ currency(budgetImpact) }}</strong>
        <div class="pm-stat-foot"><span>正数为追加</span><span class="pm-muted">含负向调减</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">当前项目</span>
        <strong class="pm-stat-value" style="font-size: 15px;">{{ project?.name || '—' }}</strong>
        <div class="pm-stat-foot"><span>{{ project?.manager }}</span><span class="pm-muted">变更控制</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="变更操作已按权限收起"
      description="当前角色可查看变更请求，以下操作已隐藏或禁用："
    />

    <div class="pm-toolbar">
      <span class="pm-muted" style="font-size: 11.5px;">变更影响将同步至基线、预算与里程碑，请在审批意见中说明结论依据。</span>
      <button v-if="canWrite" class="pm-btn copper small" type="button" @click="openForm">+ 发起变更</button>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载变更请求…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="变更请求加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!changes.length"
      state="empty"
      title="暂无变更请求"
      description="范围、预算或进度调整请通过变更请求发起审批。"
    />
    <div v-else class="pm-table-wrap">
      <table class="pm-table">
        <thead>
          <tr>
            <th>编号 / 标题</th>
            <th>状态</th>
            <th>变更原因</th>
            <th>范围影响</th>
            <th class="is-right">预算影响</th>
            <th class="is-right">进度影响</th>
            <th>提出 / 审批</th>
            <th class="is-right">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in changes" :key="item.id">
            <td>
              <span class="pm-cell-main">{{ item.title }}</span>
              <span class="pm-cell-sub"><span class="pm-cell-no">{{ item.no }}</span> · {{ item.requester }}</span>
            </td>
            <td><StatusBadge kind="change" :value="item.status" /></td>
            <td class="pm-cell-sub" style="max-width: 220px;">{{ item.reason }}</td>
            <td class="pm-cell-sub" style="max-width: 260px;">{{ item.scopeImpact || '—' }}</td>
            <td class="is-right">
              <span class="pm-num" :class="{ 'pm-danger-text': item.budgetDelta > 0, 'pm-ok-text': item.budgetDelta < 0 }">
                {{ item.budgetDelta > 0 ? '+' : '' }}{{ currency(item.budgetDelta) }}
              </span>
            </td>
            <td class="is-right">
              <span class="pm-num">{{ item.scheduleDeltaDays > 0 ? '+' : '' }}{{ item.scheduleDeltaDays }} 天</span>
            </td>
            <td class="pm-cell-sub">
              {{ dateText(item.createdAt) }}<br />
              {{ item.approver ? `${item.approver} · ${dateText(item.decidedAt)}` : '待审批' }}
            </td>
            <td class="is-right">
              <button
                v-if="canApprove && item.status === 'PENDING'"
                class="pm-link-btn"
                type="button"
                @click="openApproval(item)"
              >审批</button>
              <span v-else class="pm-muted">{{ item.comment || '—' }}</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="dialog.open" class="pm-modal-mask" role="presentation" @click.self="dialog.open = false">
      <div class="pm-modal" role="dialog" aria-modal="true">
        <header class="pm-modal-head">
          <h2>发起变更请求</h2>
          <p class="pm-muted">{{ project?.name }}</p>
        </header>
        <div class="pm-modal-body">
          <div class="pm-form-grid">
            <label class="pm-field is-span-2">
              <span class="pm-field-label">变更标题 *</span>
              <input v-model="form.title" class="pm-input" aria-label="变更标题" />
            </label>
            <label class="pm-field is-span-2">
              <span class="pm-field-label">变更原因 *</span>
              <textarea v-model="form.reason" class="pm-textarea" rows="2" aria-label="变更原因"></textarea>
            </label>
            <label class="pm-field is-span-2">
              <span class="pm-field-label">范围与工作量影响</span>
              <textarea v-model="form.scopeImpact" class="pm-textarea" rows="2" aria-label="范围影响"></textarea>
            </label>
            <label class="pm-field">
              <span class="pm-field-label">预算影响（元）</span>
              <input v-model.number="form.budgetDelta" class="pm-input" type="number" aria-label="预算影响" />
            </label>
            <label class="pm-field">
              <span class="pm-field-label">进度影响（天）</span>
              <input v-model.number="form.scheduleDeltaDays" class="pm-input" type="number" aria-label="进度影响" />
            </label>
          </div>
          <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
        </div>
        <footer class="pm-modal-foot">
          <button class="pm-btn" type="button" @click="dialog.open = false">取消</button>
          <button class="pm-btn primary" type="button" :disabled="saving" @click="submitForm">
            {{ saving ? '提交中…' : '提交变更' }}
          </button>
        </footer>
      </div>
    </div>

    <ApprovalDialog
      v-if="approvalTarget"
      title="变更审批"
      :subtitle="`${approvalTarget.no} · ${approvalTarget.title}`"
      :submitting="approvalSubmitting"
      :error="approvalError"
      @close="approvalTarget = null"
      @submit="submitApproval"
    />
  </section>
</template>
