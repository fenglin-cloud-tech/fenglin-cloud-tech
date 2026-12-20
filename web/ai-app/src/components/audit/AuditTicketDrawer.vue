<script setup>
import { computed, ref } from 'vue'
import StatusState from '../StatusState.vue'
import { AUDIT_ACTION_MAP, AUDIT_STATUS_LABELS, AUDIT_ACTIONS, RISK_LEVEL_MAP } from '../../constants'
import { formatDateTime, formatNumber, riskTone } from '../../format'

const props = defineProps({
  ticket: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, required: true },
  busy: { type: Boolean, default: false },
  trail: { type: Array, default: () => [] }
})

const emit = defineEmits(['close', 'retry', 'review'])

const comment = ref('')
const localError = ref('')

const levelMeta = computed(() => RISK_LEVEL_MAP[props.ticket?.level] || RISK_LEVEL_MAP.LOW)
const scoreTone = computed(() => riskTone(props.ticket?.riskScore))
const suggestion = computed(() => props.ticket?.suggestion || {})
const suggestionMeta = computed(() =>
  AUDIT_ACTION_MAP[suggestion.value.action] || { label: '待人工复核', tone: 'warn' })
const pending = computed(() => props.ticket?.status === 'PENDING')

function actionStateOf(action) {
  if (action === 'APPROVE') {
    return props.actions.approve
  }
  return action === 'RETURN' ? props.actions.return : props.actions.escalate
}

function submit(action) {
  localError.value = ''
  if (!props.ticket) {
    return
  }
  if (!pending.value) {
    localError.value = '该单据已完成复核，不能重复处理'
    return
  }
  if (action !== 'APPROVE' && !comment.value.trim()) {
    localError.value = action === 'RETURN' ? '退回需填写复核意见，便于申请人补充材料' : '转人工需填写转办理由'
    return
  }
  emit('review', {
    action,
    comment: comment.value.trim()
  })
}
</script>

<template>
  <div class="ai-drawer-backdrop" @click.self="emit('close')"></div>
  <aside class="ai-drawer ai-audit-drawer" aria-label="单据复核详情">
    <header class="ai-drawer-head">
      <div>
        <span class="ai-drawer-kicker">AUDIT REVIEW</span>
        <h2>{{ ticket?.no || ticket?.id || '单据详情' }}</h2>
        <p v-if="ticket" class="ai-muted">
          {{ ticket.type }} · {{ ticket.applicant }} · {{ ticket.department }}
        </p>
      </div>
      <button class="ai-icon-btn" type="button" aria-label="关闭详情" @click="emit('close')">×</button>
    </header>

    <StatusState v-if="loading" state="loading" title="正在加载单据与命中规则…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="单据详情加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <template v-else-if="ticket">
      <div class="ai-audit-hero">
        <div class="ai-audit-score" :class="`tone-${scoreTone}`">
          <span>风险分</span>
          <strong>{{ ticket.riskScore }}</strong>
          <em>{{ levelMeta.label }}</em>
        </div>
        <div class="ai-audit-facts">
          <div><span>单据金额</span><b>¥{{ formatNumber(ticket.amount, 2) }}</b></div>
          <div><span>供应商 / 收款方</span><b>{{ ticket.vendor }}</b></div>
          <div><span>提交时间</span><b>{{ formatDateTime(ticket.submittedAt) }}</b></div>
          <div><span>当前状态</span><b>{{ AUDIT_STATUS_LABELS[ticket.status] || ticket.status }}</b></div>
          <div><span>命中规则</span><b>{{ ticket.hitCount === null ? '—' : `${ticket.hitCount} 条` }}</b></div>
          <div><span>附件</span><b>{{ ticket.attachmentCount ?? ticket.attachments.length }} 份</b></div>
        </div>
      </div>

      <section class="ai-suggestion-card" :class="`tone-${suggestionMeta.tone}`">
        <div class="ai-suggestion-head">
          <span class="ai-kicker">AI 建议动作</span>
          <strong>{{ suggestionMeta.label }}</strong>
          <span v-if="suggestion.confidence !== null && suggestion.confidence !== undefined" class="ai-chip">置信度 {{ Math.round((suggestion.confidence || 0) * 100) }}%</span>
        </div>
        <p>{{ suggestion.reason }}</p>
      </section>

      <section class="ai-detail-block">
        <div class="ai-detail-block-head">
          <h3>命中规则明细</h3>
          <span class="ai-muted">按权重降序 · 风险分 {{ ticket.riskScore }}</span>
        </div>
        <table class="ai-table ai-rule-table">
          <thead>
            <tr><th>规则</th><th>权重 / 级别</th><th>结果</th><th>证据</th></tr>
          </thead>
          <tbody>
            <tr v-for="rule in ticket.rules" :key="rule.code" :class="{ 'is-hit': rule.hit }">
              <td>
                <div class="ai-cell-main">{{ rule.name }}</div>
                <div class="ai-cell-sub"><code>{{ rule.code }}</code> · {{ rule.description }}</div>
              </td>
              <td class="ai-num">{{ rule.weight ?? rule.level ?? '—' }}</td>
              <td>
                <span class="ai-tag" :class="rule.hit ? 'tone-danger' : 'is-soft'">
                  {{ rule.hit ? '命中' : '未命中' }}
                </span>
              </td>
              <td class="ai-rule-evidence">{{ rule.evidence }}</td>
            </tr>
          </tbody>
        </table>
      </section>

      <section v-if="ticket.attachments.length" class="ai-detail-block">
        <h3>附件与凭证</h3>
        <div class="ai-attachment-list">
          <span v-for="file in ticket.attachments" :key="file.name" class="ai-attachment">
            <span class="ai-attachment-mark" aria-hidden="true">PDF</span>
            <span>{{ file.name }}</span>
            <em class="ai-muted">{{ file.size }}</em>
          </span>
        </div>
      </section>
      <p v-else class="ai-muted">
        附件 {{ ticket.attachmentCount ?? 0 }} 份：接口契约仅提供附件数量，原件请在单据源系统查阅。
      </p>

      <section v-if="ticket.history.length" class="ai-detail-block">
        <h3>处理轨迹</h3>
        <ol class="ai-timeline">
          <li v-for="(item, index) in ticket.history" :key="`${item.at}-${index}`">
            <span class="ai-timeline-dot" aria-hidden="true"></span>
            <div class="ai-timeline-head">
              <strong>{{ item.actor }}</strong>
              <span class="ai-muted">{{ formatDateTime(item.at) }}</span>
              <span class="ai-chip">{{ item.label }}</span>
            </div>
            <p>{{ item.note }}</p>
          </li>
        </ol>
      </section>

      <section class="ai-detail-block">
        <h3>审计留痕</h3>
        <ul v-if="trail.length" class="ai-trail-list">
          <li v-for="item in trail" :key="item.id">
            <span class="ai-trail-action">{{ item.actionLabel }}</span>
            <div>
              <strong>{{ item.actor }}</strong>
              <span class="ai-muted">{{ formatDateTime(item.at) }} · {{ item.ip }}</span>
              <p>{{ item.comment }}</p>
            </div>
          </li>
        </ul>
        <p v-else class="ai-muted">该单据暂无复核留痕，完成处理后将自动归档。</p>
      </section>

      <footer class="ai-audit-actions">
        <label class="ai-field">
          <span>复核意见</span>
          <textarea
            v-model="comment"
            rows="2"
            :disabled="!pending || busy"
            placeholder="通过可不填；退回与转人工需说明原因，将写入审计留痕"
          ></textarea>
        </label>
        <p v-if="localError" class="ai-error-text">{{ localError }}</p>
        <div class="ai-audit-action-row">
          <button
            v-for="action in AUDIT_ACTIONS"
            :key="action.value"
            class="ai-btn"
            :class="action.value === 'APPROVE' ? 'primary' : 'ghost'"
            type="button"
            :data-test="`audit-action-${action.value.toLowerCase()}`"
            :disabled="!pending || !actionStateOf(action.value).allowed || busy"
            :title="actionStateOf(action.value).reason || action.description"
            @click="submit(action.value)"
          >
            {{ busy ? '处理中…' : action.label }}
          </button>
        </div>
        <p v-if="!pending" class="ai-warn-text">
          该单据已完成复核，不能重复处理；如需变更请发起人工复核流程。
        </p>
      </footer>
    </template>
  </aside>
</template>
