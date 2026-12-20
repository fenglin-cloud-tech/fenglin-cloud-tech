<script setup>
import { computed, ref, watch } from 'vue'
import { formatAmount, formatDateTime } from '../format'
import { hasPermission } from '../store'
import { TODO_PRIORITY_META, TODO_STATUS_META, todoTypeLabel } from '../constants'

const props = defineProps({
  todo: { type: Object, default: null },
  open: { type: Boolean, default: false },
  busy: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'approve', 'reject'])

const mode = ref('')
const comment = ref('')
const reason = ref('')
const validation = ref('')

const statusMeta = computed(() => TODO_STATUS_META[props.todo?.status] || TODO_STATUS_META.PENDING)
const priorityMeta = computed(() => TODO_PRIORITY_META[props.todo?.priority] || TODO_PRIORITY_META.LOW)
const actionable = computed(() => props.todo?.status === 'PENDING')
// 审批动作按权限点渲染：无 workbench:todo:approve 的角色不展示通过/驳回，避免点了才 403
const canApprove = computed(() => hasPermission('workbench:todo:approve'))

watch(
  () => props.todo?.id,
  () => {
    mode.value = ''
    comment.value = ''
    reason.value = ''
    validation.value = ''
  }
)

watch(
  () => props.open,
  value => {
    if (!value) {
      mode.value = ''
      validation.value = ''
    }
  }
)

function start(nextMode) {
  mode.value = nextMode
  validation.value = ''
}

function cancel() {
  mode.value = ''
  validation.value = ''
}

function confirm() {
  if (mode.value === 'REJECT' && !reason.value.trim()) {
    validation.value = '请填写驳回原因'
    return
  }
  if (mode.value === 'APPROVE') {
    emit('approve', comment.value.trim())
    return
  }
  if (mode.value === 'REJECT') {
    emit('reject', reason.value.trim())
  }
}
</script>

<template>
  <div v-if="open && todo" class="drawer-mask" @click.self="emit('close')">
    <aside class="drawer" role="dialog" aria-modal="true" :aria-label="`待办详情：${todo.title}`">
      <header class="drawer-head">
        <div>
          <div class="drawer-kicker">
            <span class="tag soft">{{ todoTypeLabel(todo.type) }}</span>
            <span class="tag" :class="`tone-${statusMeta.tone}`">{{ statusMeta.label }}</span>
            <span class="tag" :class="`tone-${priorityMeta.tone}`">{{ priorityMeta.label }}</span>
          </div>
          <h2>{{ todo.title }}</h2>
          <p class="muted drawer-source">{{ todo.sourceApp?.name }} · {{ todo.applicant }}</p>
        </div>
        <button class="icon-btn" type="button" aria-label="关闭详情" @click="emit('close')">×</button>
      </header>

      <div class="drawer-body">
        <p v-if="todo.summary" class="drawer-summary">{{ todo.summary }}</p>

        <dl v-if="todo.amount !== null && todo.amount !== undefined" class="drawer-amount">
          <dt>待审批金额</dt>
          <dd>{{ formatAmount(todo.amount, todo.currency) }}</dd>
        </dl>

        <section class="drawer-section">
          <h3>基本信息</h3>
          <dl class="kv">
            <template v-for="field in todo.detail?.fields || []" :key="field.label">
              <dt>{{ field.label }}</dt>
              <dd>{{ field.value }}</dd>
            </template>
            <dt>提交时间</dt>
            <dd>{{ formatDateTime(todo.submittedAt) }}</dd>
          </dl>
        </section>

        <section v-if="todo.detail?.attachments?.length" class="drawer-section">
          <h3>附件</h3>
          <ul class="attachment-list">
            <li v-for="file in todo.detail.attachments" :key="file.name">
              <span class="attachment-name">{{ file.name }}</span>
              <span class="muted">{{ file.size }}</span>
            </li>
          </ul>
        </section>

        <section v-if="todo.detail?.timeline?.length" class="drawer-section">
          <h3>处理记录</h3>
          <ol class="timeline">
            <li v-for="(node, index) in todo.detail.timeline" :key="index">
              <span class="timeline-dot" aria-hidden="true"></span>
              <div>
                <div class="timeline-text">{{ node.text }}</div>
                <div class="muted timeline-time">{{ formatDateTime(node.at) }}</div>
              </div>
            </li>
          </ol>
        </section>

        <section v-if="todo.resolution" class="drawer-section">
          <h3>处理结果</h3>
          <p class="muted">
            {{ todo.resolution.operator }} ·
            {{ todo.resolution.action === 'APPROVED' ? '通过' : '驳回' }} ·
            {{ formatDateTime(todo.resolution.resolvedAt) }}
          </p>
          <p v-if="todo.resolution.comment">{{ todo.resolution.comment }}</p>
        </section>

        <p v-if="error" class="error">{{ error }}</p>
      </div>

      <footer class="drawer-foot">
        <template v-if="actionable && canApprove">
          <template v-if="!mode">
            <button class="btn" type="button" :disabled="busy" @click="start('REJECT')">驳回</button>
            <button class="btn primary" type="button" :disabled="busy" @click="start('APPROVE')">通过</button>
          </template>
          <template v-else>
            <div class="drawer-confirm">
              <label v-if="mode === 'APPROVE'" class="field">
                <span>审批意见（选填）</span>
                <textarea v-model="comment" rows="2" placeholder="可填写审批说明"></textarea>
              </label>
              <label v-else class="field">
                <span>驳回原因（必填）</span>
                <textarea v-model="reason" rows="3" placeholder="请说明驳回原因，便于申请人修改"></textarea>
              </label>
              <p v-if="validation" class="error">{{ validation }}</p>
              <div class="drawer-confirm-actions">
                <button class="btn" type="button" :disabled="busy" @click="cancel">取消</button>
                <button
                  class="btn"
                  :class="mode === 'APPROVE' ? 'primary' : 'danger'"
                  type="button"
                  :disabled="busy"
                  @click="confirm"
                >
                  {{ busy ? '提交中…' : mode === 'APPROVE' ? '确认通过' : '确认驳回' }}
                </button>
              </div>
            </div>
          </template>
        </template>
        <p v-else-if="actionable" class="muted drawer-resolved" data-testid="no-approve-permission">
          当前角色无审批权限（workbench:todo:approve），仅可查看待办详情。
        </p>
        <p v-else class="muted drawer-resolved">该待办已处理，无需重复操作。</p>
      </footer>
    </aside>
  </div>
</template>
