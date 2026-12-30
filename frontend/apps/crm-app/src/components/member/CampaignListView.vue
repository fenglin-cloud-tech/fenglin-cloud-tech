<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { CAMPAIGN_CHANNELS, CAMPAIGN_STATUSES, CAMPAIGN_TYPES } from '../../constants'
import { compactCurrency, currency, dateText, percent, ratioPercent } from '../../format'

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
  type: props.filters.type || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  form.type = 'ALL'
  emit('reset')
}

function typeText(value) {
  return CAMPAIGN_TYPES.find(item => item.value === value)?.label || value
}

function channelText(value) {
  return CAMPAIGN_CHANNELS.find(item => item.value === value)?.label || value
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat">
        <span class="crm-stat-label">营销活动</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>进行中</span><span class="crm-ok-text">{{ summary.running }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">活动预算</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.budget) }}</strong>
        <div class="crm-stat-foot"><span>已投入</span><span class="crm-warn-text">{{ compactCurrency(summary.cost) }}</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">活动收入</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.revenue) }}</strong>
        <div class="crm-stat-foot"><span>订单数</span><span class="crm-muted">{{ summary.orderCount }} 单</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">整体 ROI</span>
        <strong class="crm-stat-value">{{ ratioPercent(summary.roi, 0) }}</strong>
        <div class="crm-stat-foot"><span>（收入 - 成本）/ 成本</span><span class="crm-muted">全活动</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">覆盖会员</span>
        <strong class="crm-stat-value">{{ Number(summary.memberCount || 0).toLocaleString() }}</strong>
        <div class="crm-stat-foot"><span>待开始</span><span class="crm-muted">{{ summary.scheduled }}</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="营销活动创建已按权限收起"
      description="当前角色可查看营销活动与 ROI，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="活动名称 / 编号 / 负责人 / 目标"
            aria-label="搜索营销活动"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">活动类型</span>
          <select v-model="form.type" class="crm-select" aria-label="活动类型">
            <option value="ALL">全部类型</option>
            <option v-for="item in CAMPAIGN_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">状态</span>
          <select v-model="form.status" class="crm-select" aria-label="活动状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in CAMPAIGN_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <button v-if="actions.campaign?.visible" class="crm-btn copper" type="button" @click="emit('create')">
        + 新建活动
      </button>
      <span v-else class="crm-muted" style="font-size: 11px;">无营销维护权限 · 仅可查看</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载营销活动…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的营销活动"
      description="新建活动并绑定客群后，可持续跟踪触达、转化与 ROI。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>活动</th>
              <th>类型 / 渠道</th>
              <th>状态</th>
              <th>目标客群</th>
              <th class="is-right">预算 / 成本</th>
              <th class="is-right">收入</th>
              <th class="is-right">ROI</th>
              <th>周期</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <button class="crm-link-btn" type="button" @click="emit('view', item)">
                  <span class="crm-cell-main">{{ item.name }}</span>
                </button>
                <span class="crm-cell-sub">{{ item.no }} · {{ item.owner || '—' }}</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ typeText(item.type) }}</span>
                <span class="crm-cell-sub">{{ channelText(item.channel) }}</span>
              </td>
              <td><StatusBadge kind="campaign" :value="item.status" /></td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.segmentName || '未绑定' }}</span>
                <span class="crm-cell-sub">{{ item.memberCount }} 人 · 转化 {{ percent(item.conversionRate, 1) }}</span>
              </td>
              <td class="is-right">
                <span class="crm-num">{{ currency(item.budget) }}</span>
                <span class="crm-cell-sub">已投 {{ compactCurrency(item.cost) }}</span>
              </td>
              <td class="is-right">
                <span class="crm-num">{{ currency(item.revenue) }}</span>
                <span class="crm-cell-sub">{{ item.orderCount }} 单</span>
              </td>
              <td class="is-right">
                <span class="crm-badge" :class="item.roi >= 1 ? 'ok' : item.roi > 0 ? 'warn' : 'gray'">
                  {{ item.cost ? ratioPercent(item.roi, 0) : '—' }}
                </span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.startDate) }}</span>
                <span class="crm-cell-sub">至 {{ dateText(item.endDate) }}</span>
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
