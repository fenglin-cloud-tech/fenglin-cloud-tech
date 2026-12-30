<script setup>
import { reactive } from 'vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { CHANNEL_ORDER_STATUSES, ORDER_PAYMENT_STATUSES } from '../../constants'
import { compactCurrency, currency, dateText } from '../../format'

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

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'confirm', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  emit('reset')
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat">
        <span class="crm-stat-label">渠道订单</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>待确认 / 在途</span><span class="crm-warn-text">{{ summary.open }} 单</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">订单金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.amount) }}</strong>
        <div class="crm-stat-foot"><span>含税</span><span class="crm-muted">CNY</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已确认</span>
        <strong class="crm-stat-value">{{ summary.confirmed }}</strong>
        <div class="crm-stat-foot"><span>待发货</span><span class="crm-muted">备货</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已发货</span>
        <strong class="crm-stat-value">{{ summary.shipped }}</strong>
        <div class="crm-stat-foot"><span>运输中</span><span class="crm-muted">签收跟踪</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已签收</span>
        <strong class="crm-stat-value crm-ok-text">{{ summary.received }}</strong>
        <div class="crm-stat-foot"><span>渠道履约</span><span class="crm-muted">完成</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="渠道订单操作已按权限收起"
      description="当前角色可查看渠道订单，以下动作已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input v-model="form.keyword" class="crm-input" type="search" placeholder="订单号 / 经销商 / 终端客户" aria-label="搜索渠道订单" @keyup.enter="search" />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">订单状态</span>
          <select v-model="form.status" class="crm-select" aria-label="订单状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in CHANNEL_ORDER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载渠道订单…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!items.length" state="empty" title="没有符合条件的渠道订单" description="调整关键词或订单状态筛选。" />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>渠道订单</th>
              <th>经销商</th>
              <th>终端客户</th>
              <th class="is-right">订单金额</th>
              <th>状态</th>
              <th>回款</th>
              <th>下单 / 预计交付</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <span class="crm-cell-main">{{ item.no }}</span>
                <span class="crm-cell-sub">{{ item.lineCount }} 行 · {{ item.owner }}</span>
              </td>
              <td>{{ item.dealerName }}</td>
              <td>{{ item.accountName }}</td>
              <td class="is-right crm-num">{{ currency(item.amount) }}</td>
              <td>
                <span class="crm-badge" :class="{
                  warn: item.status === 'SUBMITTED',
                  info: item.status === 'CONFIRMED',
                  copper: item.status === 'SHIPPED',
                  ok: item.status === 'RECEIVED',
                  gray: ['CLOSED', 'CANCELLED'].includes(item.status)
                }">{{ CHANNEL_ORDER_STATUSES.find(state => state.value === item.status)?.label || item.status }}</span>
              </td>
              <td>
                <span class="crm-badge" :class="{
                  danger: item.paymentStatus === 'UNPAID',
                  warn: item.paymentStatus === 'PARTIALLY_PAID',
                  ok: item.paymentStatus === 'PAID'
                }">{{ ORDER_PAYMENT_STATUSES.find(state => state.value === item.paymentStatus)?.label || item.paymentStatus }}</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.orderDate) }}</span>
                <span class="crm-cell-sub">交付 {{ dateText(item.expectedDate) }}</span>
              </td>
              <td class="is-right">
                <button
                  v-if="item.status === 'SUBMITTED' && actions.order?.visible"
                  class="crm-link-btn"
                  type="button"
                  @click="emit('confirm', item)"
                >
                  确认订单
                </button>
                <span v-else class="crm-muted" style="font-size: 11px;">
                  {{ item.status === 'SUBMITTED' ? '无确认权限' : '—' }}
                </span>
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
