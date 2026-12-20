<script setup>
import { computed } from 'vue'
import StatusBadge from './StatusBadge.vue'
import StatusState from './StatusState.vue'
import { AUXILIARY_LABELS, voucherStatusMeta } from '../constants'
import { amountCell, fileSizeText, money } from '../format'

const props = defineProps({
  voucher: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) },
  periodName: { type: String, default: '' }
})

const emit = defineEmits(['back', 'retry', 'action', 'edit'])

const statusMeta = computed(() => voucherStatusMeta(props.voucher?.status))

const blockedReasons = computed(() => {
  const labels = {
    edit: '编辑',
    submit: '提交审核',
    review: '审核',
    post: '记账',
    reverse: '红冲'
  }
  return Object.entries(props.actions || {})
    .filter(([, state]) => state && state.visible && !state.allowed && state.reason)
    .map(([key, state]) => ({ key, label: labels[key] || key, reason: state.reason }))
})

const steps = computed(() => {
  const voucher = props.voucher
  if (!voucher) {
    return []
  }
  return [
    { key: 'created', label: '制单', who: voucher.createdBy, at: voucher.createdAt },
    { key: 'reviewed', label: '审核', who: voucher.reviewedBy, at: voucher.reviewedAt },
    { key: 'posted', label: '记账', who: voucher.postedBy, at: voucher.postedAt }
  ]
})

function auxiliaryText(auxiliary = {}) {
  const parts = Object.entries(auxiliary || {})
    .filter(([, value]) => value)
    .map(([key, value]) => `${AUXILIARY_LABELS[key] || key}：${value}`)
  return parts.join('；')
}

function run(action) {
  const state = props.actions?.[action]
  if (!state || !state.allowed) {
    return
  }
  emit('action', action)
}

const linkedText = computed(() => {
  const parts = []
  if (props.voucher?.reversalOf) {
    parts.push(`关联凭证 ${props.voucher.reversalOf}`)
  }
  if (props.voucher?.reversedBy) {
    parts.push(`红冲人 ${props.voucher.reversedBy} · ${formatTime(props.voucher.reversedAt)}`)
  }
  return parts.length ? `红冲关系：${parts.join('；')}` : ''
})

function formatTime(value) {
  if (!value) {
    return '—'
  }
  return String(value).replace('T', ' ').slice(0, 19)
}
</script>

<template>
  <section class="fin-voucher-detail">
    <div class="fin-detail-bar">
      <button class="fin-btn small" type="button" @click="emit('back')">← 返回凭证列表</button>
      <button class="fin-btn small ghost" type="button" @click="emit('retry')">刷新</button>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载凭证…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="凭证加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState v-else-if="!voucher" state="empty" title="未找到该凭证" description="凭证可能已被删除或不属于当前租户" />

    <template v-else>
      <div class="fin-card fin-detail-head">
        <div class="fin-detail-title">
          <div class="fin-name-line">
            <h3 class="fin-num">{{ voucher.no }}</h3>
            <StatusBadge :label="statusMeta.label" :tone="statusMeta.tone" />
            <StatusBadge v-if="voucher.balanced" label="借贷平衡" tone="ok" outline />
            <StatusBadge v-else label="借贷不平" tone="danger" outline />
          </div>
          <p class="fin-muted">{{ voucher.summary }}</p>
        </div>
        <div class="fin-actions">
          <button
            v-if="actions.edit?.visible"
            class="fin-btn small"
            type="button"
            :disabled="!actions.edit.allowed"
            :title="actions.edit.reason"
            @click="emit('edit')"
          >
            编辑凭证
          </button>
          <button
            v-if="actions.submit?.visible"
            class="fin-btn small primary"
            type="button"
            :disabled="!actions.submit.allowed"
            :title="actions.submit.reason"
            @click="run('submit')"
          >
            提交审核
          </button>
          <button
            v-if="actions.review?.visible"
            class="fin-btn small primary"
            type="button"
            :disabled="!actions.review.allowed"
            :title="actions.review.reason"
            @click="run('review')"
          >
            审核通过
          </button>
          <button
            v-if="actions.post?.visible"
            class="fin-btn small primary"
            type="button"
            :disabled="!actions.post.allowed"
            :title="actions.post.reason"
            @click="run('post')"
          >
            记账
          </button>
          <button
            v-if="actions.reverse?.visible"
            class="fin-btn small danger"
            type="button"
            :disabled="!actions.reverse.allowed"
            :title="actions.reverse.reason"
            @click="run('reverse')"
          >
            红冲
          </button>
        </div>
      </div>

      <div v-if="blockedReasons.length" class="fin-blocked">
        <span class="fin-blocked-title">当前不可执行的操作</span>
        <ul>
          <li v-for="item in blockedReasons" :key="item.key">
            <b>{{ item.label }}</b>：{{ item.reason }}
          </li>
        </ul>
      </div>

      <div class="fin-grid-2">
        <div class="fin-card">
          <div class="fin-card-head">
            <h3>凭证信息</h3>
            <span class="fin-muted">{{ periodName || voucher.period }}</span>
          </div>
          <dl class="fin-kv">
            <dt>会计期间</dt>
            <dd>{{ periodName || voucher.period }}</dd>
            <dt>凭证日期</dt>
            <dd>{{ voucher.date }}</dd>
            <dt>凭证类型</dt>
            <dd>{{ voucher.type || '记' }}账凭证</dd>
            <dt>制单人</dt>
            <dd>{{ voucher.createdBy || '—' }} · {{ formatTime(voucher.createdAt) }}</dd>
            <dt>审核人</dt>
            <dd>{{ voucher.reviewedBy || '—' }} · {{ formatTime(voucher.reviewedAt) }}</dd>
            <dt>记账人</dt>
            <dd>{{ voucher.postedBy || '—' }} · {{ formatTime(voucher.postedAt) }}</dd>
            <dt>附件</dt>
            <dd>{{ voucher.attachments?.length || 0 }} 个（元数据占位）</dd>
          </dl>
          <p v-if="linkedText" class="fin-linked-tip">{{ linkedText }}</p>
        </div>

        <div class="fin-card">
          <div class="fin-card-head">
            <h3>流转记录</h3>
            <span class="fin-muted">三权分离校验</span>
          </div>
          <ol class="fin-timeline">
            <li v-for="step in steps" :key="step.key">
              <span class="fin-timeline-dot" :class="{ done: step.who }" aria-hidden="true"></span>
              <div>
                <p class="fin-timeline-title">{{ step.label }}<span v-if="step.who" class="fin-timeline-who">{{ step.who }}</span></p>
                <p class="fin-muted fin-timeline-meta">{{ step.who ? formatTime(step.at) : '待处理' }}</p>
              </div>
            </li>
          </ol>
          <p class="fin-muted fin-timeline-note">
            制单、审核、记账须由不同人员完成；同一人不可交叉执行相邻环节。
          </p>
        </div>
      </div>

      <div class="fin-card">
        <div class="fin-card-head">
          <h3>会计分录</h3>
          <span class="fin-muted">共 {{ voucher.lines?.length || 0 }} 行</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table fin-entry-table">
            <thead>
              <tr>
                <th class="fin-col-index">#</th>
                <th>摘要</th>
                <th>会计科目</th>
                <th>辅助核算</th>
                <th class="right">借方金额</th>
                <th class="right">贷方金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(line, index) in voucher.lines" :key="line.id || index">
                <td class="fin-col-index">{{ index + 1 }}</td>
                <td data-label="摘要">{{ line.summary || '—' }}</td>
                <td data-label="会计科目">
                  <span class="fin-code">{{ line.accountCode }}</span>
                  <span class="fin-account-name">{{ line.accountName }}</span>
                </td>
                <td data-label="辅助核算" class="fin-aux-cell">{{ auxiliaryText(line.auxiliary) || '—' }}</td>
                <td data-label="借方金额" class="right fin-num">{{ amountCell(line.debit) }}</td>
                <td data-label="贷方金额" class="right fin-num">{{ amountCell(line.credit) }}</td>
              </tr>
            </tbody>
            <tfoot>
              <tr>
                <td colspan="4" class="right fin-total-label">合计</td>
                <td class="right fin-num fin-strong">{{ money(voucher.debitTotal) }}</td>
                <td class="right fin-num fin-strong">{{ money(voucher.creditTotal) }}</td>
              </tr>
            </tfoot>
          </table>
        </div>
      </div>

      <div class="fin-card">
        <div class="fin-card-head">
          <h3>附件</h3>
          <span class="fin-muted">仅保存附件元数据，文件由对象存储托管</span>
        </div>
        <ul v-if="voucher.attachments?.length" class="fin-attach-list">
          <li v-for="file in voucher.attachments" :key="file.name">
            <span class="fin-attach-icon" aria-hidden="true">PDF</span>
            <span class="fin-attach-name">{{ file.name }}</span>
            <span class="fin-muted fin-num">{{ fileSizeText(file.size) }}</span>
            <StatusBadge label="占位" tone="gray" outline />
          </li>
        </ul>
        <p v-else class="fin-muted fin-empty-line">本凭证暂无附件；可在编辑凭证时添加附件占位。</p>
      </div>
    </template>
  </section>
</template>
