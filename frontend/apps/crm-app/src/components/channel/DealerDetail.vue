<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { ADMISSION_STAGES, DEALER_LEVELS, metaOf } from '../../constants'
import { currency, dateText, percent, timeText } from '../../format'

const props = defineProps({
  dealer: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'approve'])

const levelMeta = computed(() => metaOf(DEALER_LEVELS, props.dealer?.level))
const logs = computed(() => props.dealer?.admissionLogs || [])
const actionLabel = { SUBMIT: '提交申请', REVIEW: '准入审核', APPROVE: '准入通过', REJECT: '准入驳回', SUSPEND: '暂停合作' }
</script>

<template>
  <div class="crm-page-stack">
    <StatusState v-if="loading" state="loading" title="正在加载经销商详情…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="dealer">
      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ dealer.name }}
            <StatusBadge kind="dealer" :value="dealer.status" />
            <span class="crm-badge" :class="levelMeta.tone">{{ levelMeta.label }}</span>
          </div>
          <span class="crm-cell-no">{{ dealer.no }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-stat-grid" style="margin-bottom: 14px;">
            <div class="crm-stat is-accent">
              <span class="crm-stat-label">年度累计销售</span>
              <strong class="crm-stat-value is-currency">{{ currency(dealer.ytdSales) }}</strong>
              <div class="crm-stat-foot"><span>目标</span><span class="crm-muted">{{ currency(dealer.annualTarget) }}</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">达成率</span>
              <strong class="crm-stat-value">{{ percent(dealer.achievementRate, 1) }}</strong>
              <div class="crm-stat-foot"><span>返利比例</span><span class="crm-muted">{{ percent(dealer.rebateRate, 1) }}</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">待结返利</span>
              <strong class="crm-stat-value is-currency">{{ currency(dealer.rebatePending) }}</strong>
              <div class="crm-stat-foot"><span>季度结算</span><span class="crm-muted">待确认</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">渠道订单 / 库存</span>
              <strong class="crm-stat-value">{{ dealer.orderCount }} 单</strong>
              <div class="crm-stat-foot"><span>库存金额</span><span class="crm-muted">{{ currency(dealer.inventoryValue) }}</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">服务工单</span>
              <strong class="crm-stat-value">{{ dealer.openTickets }} 单</strong>
              <div class="crm-stat-foot"><span>在办</span><span class="crm-muted">售后协同</span></div>
            </div>
          </div>

          <dl class="crm-facts">
            <div class="crm-fact"><dt>区域</dt><dd>{{ dealer.region }} · {{ dealer.city }}</dd></div>
            <div class="crm-fact"><dt>联系人</dt><dd>{{ dealer.contact }} {{ dealer.phone }}</dd></div>
            <div class="crm-fact"><dt>邮箱</dt><dd>{{ dealer.email || '—' }}</dd></div>
            <div class="crm-fact"><dt>税号</dt><dd>{{ dealer.taxNo || '—' }}</dd></div>
            <div class="crm-fact"><dt>信用额度</dt><dd>{{ currency(dealer.creditLimit) }}</dd></div>
            <div class="crm-fact"><dt>保证金</dt><dd>{{ currency(dealer.deposit) }}</dd></div>
            <div class="crm-fact"><dt>渠道负责人</dt><dd>{{ dealer.owner }}</dd></div>
            <div class="crm-fact"><dt>签约日期</dt><dd>{{ dateText(dealer.signedAt) }}</dd></div>
            <div class="crm-fact"><dt>准入阶段</dt><dd>{{ metaOf(ADMISSION_STAGES, dealer.admissionStage).label }}</dd></div>
            <div class="crm-fact"><dt>提交时间</dt><dd>{{ timeText(dealer.submittedAt) }}</dd></div>
            <div v-if="dealer.rejectReason" class="crm-fact span-2"><dt>驳回原因</dt><dd class="crm-danger-text">{{ dealer.rejectReason }}</dd></div>
            <div v-if="dealer.remark" class="crm-fact span-2"><dt>备注</dt><dd>{{ dealer.remark }}</dd></div>
          </dl>

          <div class="crm-actions" style="justify-content: flex-start; margin-top: 16px;">
            <button
              v-if="actions.approve?.visible"
              class="crm-btn primary small"
              type="button"
              :disabled="!actions.approve.allowed"
              :title="actions.approve.reason"
              @click="emit('approve')"
            >
              准入审批
            </button>
            <span v-if="!actions.approve?.visible" class="crm-muted" style="font-size: 11.5px;">
              {{ actions.approve?.reason || '当前角色无准入审批权限' }}，仅可查看经销商档案。
            </span>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">准入与变更记录 <em>{{ logs.length }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">申请 / 审批 / 等级调整</span>
        </div>
        <div class="crm-card-body">
          <div v-if="logs.length" class="crm-timeline">
            <div v-for="item in [...logs].reverse()" :key="item.id" class="crm-timeline-item" :class="item.action === 'REJECT' ? 'is-danger' : item.action === 'APPROVE' ? 'is-ok' : ''">
              <span class="crm-timeline-dot" aria-hidden="true"></span>
              <div class="crm-timeline-body">
                <div class="crm-timeline-title">{{ actionLabel[item.action] || item.action }}</div>
                <div class="crm-timeline-meta">{{ item.actor }} · {{ timeText(item.at) }}</div>
                <p class="crm-timeline-content">{{ item.comment }}</p>
              </div>
            </div>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无准入记录。</p>
        </div>
      </section>
    </template>
  </div>
</template>
