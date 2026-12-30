<script setup>
import { computed, ref } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { BANK_BATCH_STATUS_MAP } from '../constants'
import { currency, dateTime, monthLabel } from '../format'

const props = defineProps({
  batches: { type: Array, default: () => [] },
  period: { type: String, default: '' },
  periods: { type: Array, default: () => [] },
  totals: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  generating: { type: Boolean, default: false },
  downloadingId: { type: String, default: '' },
  canGenerate: { type: Boolean, default: false },
  actionNotice: { type: String, default: '' },
  actionError: { type: String, default: '' }
})

const emit = defineEmits(['period-change', 'generate', 'download', 'retry'])

const bank = ref('招商银行')

const currentBatch = computed(() => props.batches.find(item => item.period === props.period) || null)

function statusOf(batch) {
  return BANK_BATCH_STATUS_MAP[batch.status] || BANK_BATCH_STATUS_MAP.GENERATED
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载银行代发批次…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="银行代发文件加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else>
    <section class="pay-toolbar">
      <div class="pay-filters">
        <label class="pay-field">
          <span class="pay-field-label">代发期间</span>
          <select
            class="pay-select"
            :value="period"
            aria-label="选择代发期间"
            @change="emit('period-change', $event.target.value)"
          >
            <option v-for="item in periods" :key="item.period" :value="item.period">{{ item.label }}</option>
          </select>
        </label>
        <label class="pay-field">
          <span class="pay-field-label">代发银行</span>
          <select v-model="bank" class="pay-select">
            <option value="招商银行">招商银行</option>
            <option value="中国工商银行">中国工商银行</option>
            <option value="中国建设银行">中国建设银行</option>
          </select>
        </label>
        <button
          v-if="canGenerate"
          class="pay-btn primary"
          type="button"
          :disabled="generating"
          @click="emit('generate', { period, bank })"
        >
          {{ generating ? '生成中…' : '生成代发文件' }}
        </button>
      </div>
      <div class="pay-toolbar-right">
        <span class="pay-muted">文件格式符合银行企业网银批量代发模板</span>
      </div>
    </section>

    <p v-if="actionError" class="pay-dialog-error">{{ actionError }}</p>
    <p v-if="actionNotice" class="pay-inline-note">{{ actionNotice }}</p>

    <section class="pay-bank-hero">
      <div class="pay-bank-hero-main">
        <span class="pay-kicker">BANK PAYMENT FILE</span>
        <h2>{{ monthLabel(period) }} 工资代发</h2>
        <p class="pay-muted">
          锁定薪酬批次后生成银行代发文件，包含员工账号、实发金额与摘要；代发结果回写后工资条状态更新为已发放。
        </p>
        <div class="pay-bank-stats">
          <div><span>代发人数</span><strong class="pay-num">{{ totals?.headcount || 0 }} 人</strong></div>
          <div><span>代发金额</span><strong class="pay-num">{{ currency(totals?.net) }}</strong></div>
          <div><span>异常账户</span><strong class="pay-num pay-danger-text">{{ totals?.invalidCount || 0 }} 张</strong></div>
        </div>
      </div>
      <div v-if="currentBatch" class="pay-bank-file">
        <div class="pay-bank-file-head">
          <StatusBadge :label="statusOf(currentBatch).label" :tone="statusOf(currentBatch).tone" />
          <span class="pay-muted">{{ currentBatch.bank }}</span>
        </div>
        <strong class="pay-bank-file-name">{{ currentBatch.fileName }}</strong>
        <dl class="pay-kv single" style="margin-top: 10px;">
          <div><dt>账户数</dt><dd class="pay-num">{{ currentBatch.accountCount }}</dd></div>
          <div><dt>代发金额</dt><dd class="pay-num">{{ currency(currentBatch.totalAmount) }}</dd></div>
          <div><dt>生成时间</dt><dd>{{ dateTime(currentBatch.createdAt) }}</dd></div>
        </dl>
        <button
          class="pay-btn primary"
          type="button"
          style="margin-top: 12px;"
          :disabled="downloadingId === currentBatch.id"
          @click="emit('download', currentBatch)"
        >
          {{ downloadingId === currentBatch.id ? '下载中…' : '下载代发文件' }}
        </button>
      </div>
      <div v-else class="pay-bank-file is-empty">
        <span class="pay-bank-file-empty">本期尚未生成代发文件</span>
        <p class="pay-muted">完成算薪审批与锁定后，点击「生成代发文件」。</p>
      </div>
    </section>

    <section class="pay-card">
      <header class="pay-card-head">
        <h2>代发批次记录</h2>
        <span class="pay-head-note">{{ batches.length }} 个批次</span>
      </header>
      <div class="pay-table-wrap" style="border: 0;">
        <table class="pay-table">
          <thead>
            <tr>
              <th>期间</th>
              <th>代发银行</th>
              <th>文件名</th>
              <th class="pay-cell-amount">账户数</th>
              <th class="pay-cell-amount">代发金额</th>
              <th>状态</th>
              <th>生成时间</th>
              <th class="pay-actions-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="batch in batches" :key="batch.id">
              <td>{{ monthLabel(batch.period) }}</td>
              <td>{{ batch.bank }}</td>
              <td class="pay-num" style="font-size: 11.5px;">{{ batch.fileName }}</td>
              <td class="pay-cell-amount pay-num">{{ batch.accountCount }}</td>
              <td class="pay-cell-amount pay-num">{{ currency(batch.totalAmount) }}</td>
              <td><StatusBadge :label="statusOf(batch).label" :tone="statusOf(batch).tone" /></td>
              <td class="pay-muted">{{ dateTime(batch.createdAt) }}</td>
              <td class="pay-actions-cell">
                <button
                  class="pay-link"
                  type="button"
                  :disabled="downloadingId === batch.id"
                  @click="emit('download', batch)"
                >
                  {{ downloadingId === batch.id ? '下载中…' : '下载' }}
                </button>
              </td>
            </tr>
            <tr v-if="!batches.length">
              <td colspan="8" class="pay-muted" style="text-align: center; padding: 22px;">
                暂无代发批次，生成后将在此追溯下载与发放状态。
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p class="pay-table-foot">
        代发文件包含员工姓名、银行账号、实发金额与摘要，下载与传输全过程记录审计日志；
        对外提供前需经薪酬经理审批，禁止通过即时通讯工具明文传输。
      </p>
    </section>
  </template>
</template>
