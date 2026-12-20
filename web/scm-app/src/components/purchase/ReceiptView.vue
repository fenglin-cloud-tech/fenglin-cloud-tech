<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { currency, dateText, percent, quantity } from '../../format'
import { purchaseActionStates } from '../../permissions'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  summary: { type: Object, default: null },
  pendingOrders: { type: Array, default: () => [] },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'receive', 'return', 'view-order', 'retry'])

const form = reactive({ keyword: '', type: 'ALL' })

function search() {
  emit('search', { ...form })
}

function actionsOf(order) {
  return purchaseActionStates(order, { permissionSet: props.permissionSet, kind: 'order' })
}
</script>

<template>
  <section>
    <div v-if="summary" class="scm-stat-grid">
      <div class="scm-stat">
        <span class="scm-stat-label">待收货订单</span>
        <strong class="scm-stat-value">{{ summary.pendingOrders }}</strong>
        <div class="scm-stat-foot"><span>已批准 / 部分收货</span><span class="scm-warn-text">按交期跟进</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">收货记录</span>
        <strong class="scm-stat-value">{{ summary.receiptCount }}</strong>
        <div class="scm-stat-foot"><span>已入库</span><span class="scm-ok-text">质检后入账</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">退货记录</span>
        <strong class="scm-stat-value">{{ summary.returnCount }}</strong>
        <div class="scm-stat-foot"><span>质量或数量差异</span><span class="scm-danger-text">需供应商确认</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="收货与退货入口已按权限收起"
      description="当前角色可查看收货记录，以下操作已隐藏或禁用："
    />

    <div class="scm-section-head">
      <div>
        <h2>待收货采购订单</h2>
        <p class="scm-muted">按订单行填写收货数量，支持分批收货并重算移动加权平均成本。</p>
      </div>
      <button class="scm-btn" type="button" @click="emit('search', { ...form })">刷新</button>
    </div>

    <div v-if="pendingOrders.length" class="scm-table-wrap" style="margin-bottom: 16px;">
      <table class="scm-table">
        <thead>
          <tr>
            <th>采购订单</th>
            <th>供应商</th>
            <th>交期</th>
            <th>已收进度</th>
            <th class="scm-cell-amount">含税金额</th>
            <th class="scm-actions-cell">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="order in pendingOrders" :key="order.id">
            <td>
              <div class="scm-cell-main">
                <strong class="scm-cell-no">{{ order.no }}</strong>
                <span class="scm-cell-sub">{{ order.warehouseName }}</span>
              </div>
            </td>
            <td>{{ order.supplierName }}</td>
            <td class="scm-cell-date">{{ dateText(order.expectedDate) }}</td>
            <td>
              <div class="scm-progress-row">
                <div class="scm-progress"><i :style="{ width: `${Math.min(100, (order.receivedRate || 0) * 100)}%` }"></i></div>
                <span class="scm-num">{{ percent(order.receivedRate) }}</span>
              </div>
            </td>
            <td class="scm-cell-amount scm-num">{{ currency(order.amountWithTax) }}</td>
            <td class="scm-actions-cell">
              <button class="scm-btn small" type="button" @click="emit('view-order', order.id)">订单详情</button>
              <button
                class="scm-btn small primary"
                type="button"
                :disabled="!actionsOf(order).receive.allowed"
                :title="actionsOf(order).receive.reason"
                @click="emit('receive', order)"
              >
                收货
              </button>
              <button
                class="scm-btn small danger"
                type="button"
                :disabled="!actionsOf(order).returnGoods.allowed"
                :title="actionsOf(order).returnGoods.reason"
                @click="emit('return', order)"
              >
                退货
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-else class="scm-empty-inline" style="margin-bottom: 16px;">
      暂无待收货订单，采购订单批准后将出现在此。
    </p>

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="form.keyword" class="scm-input" type="search" placeholder="收货单号 / 订单号 / 供应商" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">类型</span>
          <select v-model="form.type" class="scm-select">
            <option value="ALL">全部</option>
            <option value="RECEIPT">收货</option>
            <option value="RETURN">退货</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载收货记录…" />
    <StatusState v-else-if="error" state="error" title="收货记录加载失败" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!items.length" state="empty" title="暂无收货或退货记录" description="办理收货后将在此生成记录。" />
    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>单据</th>
              <th>类型</th>
              <th>采购订单</th>
              <th>供应商</th>
              <th>日期</th>
              <th>仓库</th>
              <th>明细</th>
              <th>操作人</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td class="scm-cell-no">{{ item.no }}</td>
              <td><StatusBadge kind="receipt" :value="item.type" /></td>
              <td class="scm-cell-no">{{ item.orderNo }}</td>
              <td>{{ item.supplierName }}</td>
              <td class="scm-cell-date">{{ dateText(item.date) }}</td>
              <td>{{ item.warehouseName }}</td>
              <td>
                <div class="scm-cell-main">
                  <span v-for="line in item.lines" :key="line.materialCode">
                    {{ line.materialName }} {{ quantity(line.quantity) }} {{ line.unit }}
                  </span>
                  <span class="scm-cell-sub">{{ item.remark }}</span>
                </div>
              </td>
              <td>{{ item.operator }}</td>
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
