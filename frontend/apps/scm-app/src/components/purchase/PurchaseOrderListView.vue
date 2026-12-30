<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { ORDER_STATUSES } from '../../constants'
import { compactCurrency, currency, dateText, percent } from '../../format'
import { purchaseActionStates } from '../../permissions'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  summary: { type: Object, default: null },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits([
  'search', 'reset', 'page-change', 'size-change', 'create', 'view', 'submit', 'approve', 'retry'
])

const form = reactive({ keyword: '', status: 'ALL' })

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  emit('reset')
}

function actionsOf(item) {
  return purchaseActionStates(item, { permissionSet: props.permissionSet, kind: 'order' })
}
</script>

<template>
  <section>
    <div v-if="summary" class="scm-stat-grid">
      <div class="scm-stat">
        <span class="scm-stat-label">采购订单</span>
        <strong class="scm-stat-value">{{ summary.total }}</strong>
        <div class="scm-stat-foot"><span>已批准 {{ summary.approved }}</span><span class="scm-warn-text">待审批 {{ summary.pendingApproval }}</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">待收货订单</span>
        <strong class="scm-stat-value">{{ summary.inReceipt }}</strong>
        <div class="scm-stat-foot"><span>已批准 / 部分收货</span><span class="scm-info-text">安排到货计划</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">订单金额</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(summary.amount) }}</strong>
        <div class="scm-stat-foot"><span>未税金额</span><span class="scm-muted">CNY</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="采购订单写操作已按权限收起"
      description="当前角色可查看采购订单，以下入口已隐藏或禁用："
    />

    <div class="scm-toolbar scm-toolbar-stack">
      <div class="scm-filter-row scm-filter-grid">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <span class="scm-search">
            <input v-model="form.keyword" class="scm-input" type="search" placeholder="订单号 / 供应商 / 采购员" @keyup.enter="search" />
          </span>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">状态</span>
          <select v-model="form.status" class="scm-select">
            <option value="ALL">全部状态</option>
            <option v-for="item in ORDER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="scm-filter-actions">
          <button class="scm-btn primary" type="button" @click="search">查询</button>
          <button class="scm-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="scm-toolbar-right">
        <button
          class="scm-btn primary"
          type="button"
          :disabled="!permissionSet?.has('scm:purchase:write')"
          :title="!permissionSet?.has('scm:purchase:write') ? '缺少权限 scm:purchase:write，无法新建采购订单' : ''"
          @click="emit('create')"
        >
          新建采购订单
        </button>
        <button class="scm-btn" type="button" @click="emit('search', { ...form })">刷新</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载采购订单…" />
    <StatusState v-else-if="error" state="error" title="采购订单加载失败" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!items.length" state="empty" title="没有匹配的采购订单" description="调整筛选条件，或从询价定标生成订单。">
      <template #action><button class="scm-btn" type="button" @click="reset">重置筛选</button></template>
    </StatusState>

    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>采购订单</th>
              <th>供应商</th>
              <th>下单 / 交期</th>
              <th class="scm-cell-amount">含税金额</th>
              <th>收货进度</th>
              <th>状态</th>
              <th>采购员</th>
              <th class="scm-actions-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id" class="is-clickable" @click="emit('view', item.id)">
              <td>
                <div class="scm-cell-main">
                  <strong class="scm-cell-no">{{ item.no }}</strong>
                  <span class="scm-cell-sub">{{ item.lines?.length ? `${item.lines.length} 行` : '明细见详情' }} · {{ item.sourceRequisitionNo || '直接下单' }}</span>
                </div>
              </td>
              <td><strong>{{ item.supplierName }}</strong><span class="scm-cell-sub">{{ item.paymentTerm }}</span></td>
              <td class="scm-cell-date">{{ dateText(item.orderDate) }}<span class="scm-cell-sub">交期 {{ dateText(item.expectedDate) }}</span></td>
              <td class="scm-cell-amount scm-num">{{ currency(item.amountWithTax) }}</td>
              <td>
                <div class="scm-progress-row">
                  <div class="scm-progress"><i :style="{ width: `${Math.min(100, (item.receivedRate || 0) * 100)}%` }"></i></div>
                  <span class="scm-num">{{ percent(item.receivedRate) }}</span>
                </div>
              </td>
              <td><StatusBadge kind="order" :value="item.status" /></td>
              <td>{{ item.buyer }}</td>
              <td class="scm-actions-cell" @click.stop>
                <button class="scm-btn small" type="button" @click="emit('view', item.id)">详情</button>
                <button
                  v-if="item.status === 'DRAFT' && actionsOf(item).submit.visible"
                  class="scm-btn small"
                  type="button"
                  :disabled="!actionsOf(item).submit.allowed"
                  :title="actionsOf(item).submit.reason"
                  @click="emit('submit', item)"
                >
                  提交审批
                </button>
                <button
                  v-if="item.status === 'PENDING_APPROVAL' && actionsOf(item).approve.visible"
                  class="scm-btn small primary"
                  type="button"
                  :disabled="!actionsOf(item).approve.allowed"
                  :title="actionsOf(item).approve.reason"
                  @click="emit('approve', item)"
                >
                  审批
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :total="total"
        :page="page"
        :size="size"
        @change="page => emit('page-change', page)"
        @size-change="size => emit('size-change', size)"
      />
    </template>
  </section>
</template>
