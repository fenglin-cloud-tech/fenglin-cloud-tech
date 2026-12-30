<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import SlaCountdown from './SlaCountdown.vue'
import {
  SERVICE_ISSUE_TYPES,
  SERVICE_PRIORITIES,
  SERVICE_REQUEST_STATUSES,
  SLA_STATUSES,
  metaOf
} from '../../constants'
import { dateText, timeText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({}) },
  summary: { type: Object, default: null },
  actions: { type: Object, default: () => ({}) },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'view', 'create', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL',
  priority: props.filters.priority || 'ALL',
  slaStatus: props.filters.slaStatus || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  form.priority = 'ALL'
  form.slaStatus = 'ALL'
  emit('reset')
}

function issueLabel(value) {
  return metaOf(SERVICE_ISSUE_TYPES, value).label
}

function priorityMeta(value) {
  return metaOf(SERVICE_PRIORITIES, value)
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-6">
      <div class="crm-stat">
        <span class="crm-stat-label">服务工单</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>今日解决</span><span class="crm-ok-text">{{ summary.resolvedToday }} 单</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">待受理 / 已派单</span>
        <strong class="crm-stat-value">{{ summary.pending }}</strong>
        <div class="crm-stat-foot"><span>待接单</span><span class="crm-warn-text">需分派</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">处理中</span>
        <strong class="crm-stat-value">{{ summary.processing }}</strong>
        <div class="crm-stat-foot"><span>工程师处理</span><span class="crm-muted">实时</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">SLA 即将超时</span>
        <strong class="crm-stat-value crm-warn-text">{{ summary.atRisk }}</strong>
        <div class="crm-stat-foot"><span>剩余不足 20%</span><span class="crm-warn-text">建议升级</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">SLA 已超时</span>
        <strong class="crm-stat-value crm-danger-text">{{ summary.breached }}</strong>
        <div class="crm-stat-foot"><span>需立即介入</span><span class="crm-danger-text">升级</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">平均满意度</span>
        <strong class="crm-stat-value">{{ summary.avgSatisfaction || '—' }}</strong>
        <div class="crm-stat-foot"><span>回访评分</span><span class="crm-muted">满分 5.0</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="服务操作已按权限收起"
      description="当前角色可查看服务工单，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="工单号 / 客户 / 产品 / 工程师"
            aria-label="搜索服务工单"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">工单状态</span>
          <select v-model="form.status" class="crm-select" aria-label="工单状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in SERVICE_REQUEST_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">优先级</span>
          <select v-model="form.priority" class="crm-select" aria-label="优先级">
            <option value="ALL">全部优先级</option>
            <option v-for="item in SERVICE_PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">SLA</span>
          <select v-model="form.slaStatus" class="crm-select" aria-label="SLA 状态">
            <option value="ALL">全部 SLA</option>
            <option v-for="item in SLA_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <div class="crm-actions">
        <button
          v-if="actions.create?.visible"
          class="crm-btn copper"
          type="button"
          @click="emit('create')"
        >
          + 受理服务请求
        </button>
        <span v-if="!actions.create?.visible" class="crm-muted" style="font-size: 11px;">
          无服务受理权限 · 仅可查看
        </span>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载服务工单…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的服务工单"
      description="可按工单号、客户或产品检索，也可受理新的服务请求。"
    >
      <template #action>
        <button
          v-if="actions.create?.visible"
          class="crm-btn copper"
          type="button"
          style="margin-top: 12px;"
          @click="emit('create')"
        >
          受理服务请求
        </button>
      </template>
    </StatusState>
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>工单</th>
              <th>客户 / 产品</th>
              <th>优先级</th>
              <th>状态</th>
              <th style="min-width: 168px;">SLA 倒计时</th>
              <th>工程师</th>
              <th class="is-right">备件</th>
              <th>回访</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <button class="crm-link-btn" type="button" @click="emit('view', item)">
                  <span class="crm-cell-main">{{ item.no }}</span>
                </button>
                <span class="crm-cell-sub">{{ issueLabel(item.issueType) }} · {{ timeText(item.reportedAt) }}</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.accountName }}</span>
                <span class="crm-cell-sub">{{ item.product }}</span>
              </td>
              <td>
                <span class="crm-badge" :class="priorityMeta(item.priority).tone">{{ priorityMeta(item.priority).label }}</span>
                <span class="crm-cell-sub">{{ item.source === 'PORTAL' ? '渠道门户' : item.source === 'EMAIL' ? '邮件受理' : item.source === 'ENGINEER' ? '工程师登记' : '电话受理' }}</span>
              </td>
              <td>
                <StatusBadge kind="serviceRequest" :value="item.status" />
                <span v-if="item.escalated" class="crm-cell-sub crm-danger-text">已升级</span>
              </td>
              <td>
                <SlaCountdown :request="item" />
                <span class="crm-cell-sub">解决时限 {{ timeText(item.resolveDueAt) }}</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.engineerName || '未派单' }}</span>
                <span class="crm-cell-sub">{{ item.engineerLevel || '—' }}</span>
              </td>
              <td class="is-right">
                <span class="crm-num">{{ item.partCount || 0 }}</span>
                <span class="crm-cell-sub">{{ item.partAmount ? `¥${item.partAmount}` : '未领用' }}</span>
              </td>
              <td>
                <span v-if="item.satisfaction" class="crm-cell-main" style="font-weight: 500;">{{ item.satisfaction }} / 5</span>
                <span v-else class="crm-muted" style="font-size: 11.5px;">待回访</span>
                <span v-if="item.followUp?.at" class="crm-cell-sub">{{ dateText(item.followUp.at) }}</span>
              </td>
              <td class="is-right">
                <div class="crm-actions">
                  <button class="crm-link-btn" type="button" @click="emit('view', item)">详情</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <Pager
        :total="total"
        :page="page"
        :size="size"
        @change="value => emit('page-change', value)"
        @size-change="value => emit('size-change', value)"
      />
    </template>
  </section>
</template>
