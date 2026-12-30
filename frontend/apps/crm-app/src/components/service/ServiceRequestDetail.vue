<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import SlaCountdown from './SlaCountdown.vue'
import {
  SERVICE_ISSUE_TYPES,
  SERVICE_PRIORITIES,
  SERVICE_SOURCES,
  VISIT_RESULTS,
  metaOf
} from '../../constants'
import { currency, timeText } from '../../format'

const props = defineProps({
  detail: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'dispatch', 'start', 'resolve', 'escalate', 'part', 'follow-up', 'close'])

const request = computed(() => props.detail?.request || null)
const records = computed(() => props.detail?.records || [])
const parts = computed(() => props.detail?.parts || [])

const priorityMeta = computed(() => metaOf(SERVICE_PRIORITIES, request.value?.priority))
const issueMeta = computed(() => metaOf(SERVICE_ISSUE_TYPES, request.value?.issueType))
const sourceLabel = computed(() => metaOf(SERVICE_SOURCES, request.value?.source).label)
const followUpResult = computed(() => metaOf(VISIT_RESULTS, request.value?.followUp?.result).label)
const partAmount = computed(() => parts.value.reduce((total, item) => total + Number(item.amount || 0), 0))
const canOperate = computed(() => Boolean(
  props.actions.dispatch?.visible
  || props.actions.resolve?.visible
  || props.actions.part?.visible
  || props.actions.close?.visible
))
</script>

<template>
  <div class="crm-page-stack">
    <StatusState v-if="loading" state="loading" title="正在加载服务工单详情…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="request">
      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ request.no }}
            <StatusBadge kind="serviceRequest" :value="request.status" />
            <span class="crm-badge" :class="priorityMeta.tone">{{ priorityMeta.label }}</span>
            <span v-if="request.escalated" class="crm-badge danger">已升级</span>
          </div>
          <span class="crm-cell-no">{{ issueMeta.label }} · {{ request.accountName }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-stat-grid" style="margin-bottom: 14px;">
            <div class="crm-stat is-accent">
              <span class="crm-stat-label">SLA 倒计时</span>
              <SlaCountdown :request="request" show-hint :can-escalate="actions.escalate?.visible" @escalate="emit('escalate')" />
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">首次响应</span>
              <strong class="crm-stat-value" style="font-size: 17px;">
                {{ request.respondedAt ? timeText(request.respondedAt) : '未响应' }}
              </strong>
              <div class="crm-stat-foot"><span>响应时限</span><span class="crm-muted">{{ request.responseMinutes }} 分钟</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">解决时限</span>
              <strong class="crm-stat-value" style="font-size: 17px;">{{ timeText(request.resolveDueAt) }}</strong>
              <div class="crm-stat-foot"><span>时限</span><span class="crm-muted">{{ request.resolveMinutes }} 分钟</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">备件成本</span>
              <strong class="crm-stat-value is-currency">{{ currency(partAmount) }}</strong>
              <div class="crm-stat-foot"><span>领用</span><span class="crm-muted">{{ parts.length }} 条</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">回访满意度</span>
              <strong class="crm-stat-value">{{ request.followUp?.satisfaction ? `${request.followUp.satisfaction} / 5` : '—' }}</strong>
              <div class="crm-stat-foot"><span>回访</span><span class="crm-muted">{{ request.followUp?.at ? timeText(request.followUp.at) : '待回访' }}</span></div>
            </div>
          </div>

          <dl class="crm-facts">
            <div class="crm-fact"><dt>客户</dt><dd>{{ request.accountName }}</dd></div>
            <div class="crm-fact"><dt>联系人</dt><dd>{{ request.contactName || '—' }} {{ request.contactPhone || '' }}</dd></div>
            <div class="crm-fact"><dt>产品 / 模块</dt><dd>{{ request.product }}</dd></div>
            <div class="crm-fact"><dt>设备序列号</dt><dd>{{ request.serialNo || '—' }}</dd></div>
            <div class="crm-fact"><dt>服务合同</dt><dd>{{ request.contractNo || '无合同（按次服务）' }}</dd></div>
            <div class="crm-fact"><dt>受理来源</dt><dd>{{ sourceLabel }}</dd></div>
            <div class="crm-fact"><dt>责任工程师</dt><dd>{{ request.engineerName || '未派单' }} {{ request.engineerPhone || '' }}</dd></div>
            <div class="crm-fact"><dt>服务负责人</dt><dd>{{ request.owner || '—' }}</dd></div>
            <div class="crm-fact span-2"><dt>问题描述</dt><dd>{{ request.description }}</dd></div>
            <div v-if="request.escalationReason" class="crm-fact span-2">
              <dt>升级原因</dt><dd class="crm-danger-text">{{ request.escalationReason }}（{{ timeText(request.escalatedAt) }}）</dd>
            </div>
          </dl>

          <div class="crm-actions" style="justify-content: flex-start; margin-top: 16px;">
            <button
              v-if="actions.dispatch?.visible"
              class="crm-btn primary small"
              type="button"
              :disabled="!actions.dispatch.allowed"
              :title="actions.dispatch.reason"
              @click="emit('dispatch')"
            >
              {{ request.engineerId ? '重新派单' : '派单' }}
            </button>
            <button
              v-if="actions.start?.visible"
              class="crm-btn copper small"
              type="button"
              :disabled="!actions.start.allowed"
              :title="actions.start.reason"
              @click="emit('start')"
            >
              开始处理
            </button>
            <button
              v-if="actions.resolve?.visible"
              class="crm-btn copper small"
              type="button"
              :disabled="!actions.resolve.allowed"
              :title="actions.resolve.reason"
              @click="emit('resolve')"
            >
              登记解决
            </button>
            <button
              v-if="actions.part?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.part.allowed"
              :title="actions.part.reason"
              @click="emit('part')"
            >
              领用备件
            </button>
            <button
              v-if="actions.followUp?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.followUp.allowed"
              :title="actions.followUp.reason"
              @click="emit('follow-up')"
            >
              登记回访
            </button>
            <button
              v-if="actions.close?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.close.allowed"
              :title="actions.close.reason"
              @click="emit('close')"
            >
              关闭工单
            </button>
            <button
              v-if="actions.escalate?.visible && !request.escalated"
              class="crm-btn danger small"
              type="button"
              :disabled="!actions.escalate.allowed"
              :title="actions.escalate.reason"
              @click="emit('escalate')"
            >
              升级
            </button>
            <span v-if="!canOperate" class="crm-muted" style="font-size: 11.5px;">
              {{ actions.dispatch?.reason || '当前角色无服务处理权限' }}，仅可查看工单与服务记录。
            </span>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">解决方案 <em>{{ request.status === 'RESOLVED' || request.status === 'CLOSED' ? '已登记' : '待登记' }}</em></div>
          <span class="crm-muted" style="font-size: 11px;">远程 / 现场 / 更换 / 返厂</span>
        </div>
        <div class="crm-card-body">
          <template v-if="request.resolution?.solution">
            <p style="margin: 0 0 8px; font-size: 13px; line-height: 1.7;">{{ request.resolution.solution }}</p>
            <span class="crm-cell-sub">
              处理方式 {{ metaOf([
                { value: 'REMOTE', label: '远程处理' },
                { value: 'ONSITE', label: '现场处理' },
                { value: 'REPLACE', label: '备件更换' },
                { value: 'RETURN', label: '返厂维修' }
              ], request.resolution.type).label }} · {{ timeText(request.resolution.at) }}
            </span>
          </template>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">
            尚未登记解决方案，处理完成后需填写处理方式与解决说明。
          </p>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">备件领用 <em>{{ parts.length }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">合计 {{ currency(partAmount) }}</span>
        </div>
        <div class="crm-card-body">
          <div v-if="parts.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 520px;">
              <thead>
                <tr>
                  <th>备件</th>
                  <th>仓库</th>
                  <th class="is-right">数量</th>
                  <th class="is-right">金额</th>
                  <th>领用人</th>
                  <th>时间</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in parts" :key="item.id">
                  <td>
                    <span class="crm-cell-main">{{ item.name }}</span>
                    <span class="crm-cell-sub">{{ item.partNo }}</span>
                  </td>
                  <td>{{ item.warehouse }}</td>
                  <td class="is-right crm-num">{{ item.quantity }} {{ item.unit }}</td>
                  <td class="is-right crm-num">{{ currency(item.amount) }}</td>
                  <td>{{ item.operator }}</td>
                  <td>{{ timeText(item.at) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无备件领用记录。</p>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">服务记录 <em>{{ records.length }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">受理 / 派单 / 处理 / 升级 / 回访</span>
        </div>
        <div class="crm-card-body">
          <div v-if="records.length" class="crm-timeline">
            <div
              v-for="item in [...records].reverse()"
              :key="item.id"
              class="crm-timeline-item"
              :class="item.type === 'ESCALATE' ? 'is-danger' : item.type === 'SOLUTION' || item.type === 'CLOSE' ? 'is-ok' : ''"
            >
              <span class="crm-timeline-dot" aria-hidden="true"></span>
              <div class="crm-timeline-body">
                <div class="crm-timeline-title">{{ item.title }}</div>
                <div class="crm-timeline-meta">{{ item.actor }} · {{ timeText(item.at) }}</div>
                <p class="crm-timeline-content">{{ item.content }}</p>
              </div>
            </div>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无服务记录。</p>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">回访与满意度</div>
          <span class="crm-muted" style="font-size: 11px;">客户确认后归档</span>
        </div>
        <div class="crm-card-body">
          <template v-if="request.followUp?.at">
            <div class="crm-facts">
              <div class="crm-fact"><dt>回访时间</dt><dd>{{ timeText(request.followUp.at) }}</dd></div>
              <div class="crm-fact"><dt>回访结果</dt><dd>{{ followUpResult }}</dd></div>
              <div class="crm-fact"><dt>满意度</dt><dd>{{ request.followUp.satisfaction }} / 5</dd></div>
              <div class="crm-fact"><dt>回访人</dt><dd>{{ request.followUp.actor || '—' }}</dd></div>
              <div class="crm-fact span-2"><dt>客户反馈</dt><dd>{{ request.followUp.comment || '—' }}</dd></div>
            </div>
          </template>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">
            工单解决后可登记回访结果与满意度评分，低分回访将进入服务质量复盘。
          </p>
        </div>
      </section>
    </template>
  </div>
</template>
