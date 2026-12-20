<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { ORDER_PAYMENT_STATUSES, ORDER_STATUSES } from '../../constants'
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

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'view', 'create', 'convert', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL',
  paymentStatus: props.filters.paymentStatus || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  form.paymentStatus = 'ALL'
  emit('reset')
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat">
        <span class="crm-stat-label">订单总数</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>未结订单</span><span class="crm-muted">{{ summary.open }} 单</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">待确认</span>
        <strong class="crm-stat-value">{{ summary.pendingConfirm }}</strong>
        <div class="crm-stat-foot"><span>草稿 / 待确认</span><span class="crm-warn-text">需处理</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">履约中</span>
        <strong class="crm-stat-value">{{ summary.shipping }}</strong>
        <div class="crm-stat-foot"><span>已发货 {{ summary.shipping }}</span><span class="crm-muted">待签收</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">订单金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.totalAmount) }}</strong>
        <div class="crm-stat-foot"><span>已回款</span><span class="crm-ok-text">{{ compactCurrency(summary.paidAmount) }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">待回款</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.outstandingAmount) }}</strong>
        <div class="crm-stat-foot"><span>逾期订单</span><span class="crm-danger-text">{{ summary.overdue }} 单</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="订单操作已按权限收起"
      description="当前角色可查看订单与履约，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="订单号 / 客户 / 负责人 / 联系人"
            aria-label="搜索订单"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">订单状态</span>
          <select v-model="form.status" class="crm-select" aria-label="订单状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in ORDER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">回款状态</span>
          <select v-model="form.paymentStatus" class="crm-select" aria-label="回款状态">
            <option value="ALL">全部回款</option>
            <option v-for="item in ORDER_PAYMENT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <div class="crm-actions">
        <button
          v-if="actions.convert?.visible"
          class="crm-btn small"
          type="button"
          :title="actions.convert.reason"
          @click="emit('convert')"
        >
          从报价 / 合同转入
        </button>
        <button
          v-if="actions.create?.visible"
          class="crm-btn copper"
          type="button"
          @click="emit('create')"
        >
          + 新建订单
        </button>
        <span v-if="!actions.create?.visible" class="crm-muted" style="font-size: 11px;">
          无订单维护权限 · 仅可查看
        </span>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载销售订单…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的销售订单"
      description="可从已批准报价或已签署合同转入订单，也可手工创建订单。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>订单</th>
              <th>客户 / 来源</th>
              <th>订单状态</th>
              <th>回款状态</th>
              <th class="is-right">含税金额</th>
              <th class="is-right">已回款</th>
              <th>履约</th>
              <th>预计交付</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <button class="crm-link-btn" type="button" @click="emit('view', item)">
                  <span class="crm-cell-main">{{ item.no }}</span>
                </button>
                <span class="crm-cell-sub">
                  {{ item.lineCount }} 行 · {{ item.owner || '—' }} · {{ dateText(item.orderDate) }}
                </span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.accountName }}</span>
                <span class="crm-cell-sub">
                  {{ item.source === 'QUOTE' ? '报价转入' : item.source === 'CONTRACT' ? '合同转入' : '手工创建' }}
                  <template v-if="item.contractId"> · 合同履约</template>
                </span>
              </td>
              <td><StatusBadge kind="order" :value="item.status" /></td>
              <td>
                <StatusBadge kind="payment" :value="item.paymentStatus" />
                <span class="crm-cell-sub">待回款 {{ currency(item.outstandingAmount) }}</span>
              </td>
              <td class="is-right"><span class="crm-num">{{ currency(item.amount) }}</span></td>
              <td class="is-right">
                <span class="crm-num">{{ currency(item.paidAmount) }}</span>
                <span class="crm-cell-sub">发票 {{ item.invoiceCount }} 张</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">发货 {{ item.shipmentCount }} · 退货 {{ item.returnCount }}</span>
                <span class="crm-cell-sub">{{ item.latestShipment?.carrier || '尚未发货' }}</span>
              </td>
              <td><span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.expectedDeliveryDate) }}</span></td>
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
