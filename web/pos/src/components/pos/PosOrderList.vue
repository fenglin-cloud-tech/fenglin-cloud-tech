<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import DrawerShell from '../DrawerShell.vue'
import PosOrderDetail from './PosOrderDetail.vue'
import RefundDialog from './RefundDialog.vue'
import CheckoutDialog from './CheckoutDialog.vue'
import { POS_ORDER_STATUSES } from '../../constants'
import { cashierActionStates } from '../../permissions'
import { currency, timeText } from '../../format'

const props = defineProps({
  storeId: { type: String, default: '' },
  client: { type: Object, required: true },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['toast'])

const { workspace } = inject('pos')

const filters = reactive({ keyword: '', status: 'ALL', scope: 'STORE' })
const page = ref(1)
const size = ref(10)
const orders = reactive({ items: [], total: 0, statusCounts: {}, loading: false, error: '' })
const detail = reactive({ open: false, loading: false, error: '', order: null })
const refund = reactive({ open: false, order: null, submitting: false, error: '' })
const checkout = reactive({ open: false, order: null, submitting: false, error: '' })

const currentOrderActions = computed(() => cashierActionStates({
  order: detail.order,
  permissionSet: props.permissionSet
}))

const canRefund = computed(() => currentOrderActions.value.refund)
const canCheckout = computed(() => currentOrderActions.value.checkout)

const statusOptions = computed(() => [
  { value: 'ALL', label: '全部', count: orders.total },
  ...POS_ORDER_STATUSES.map(item => ({
    value: item.value,
    label: item.label,
    tone: item.tone,
    count: orders.statusCounts[item.value] || 0
  }))
])

async function loadOrders() {
  orders.loading = true
  orders.error = ''
  try {
    const data = await props.client.orders({
      keyword: filters.keyword.trim() || undefined,
      status: filters.status === 'ALL' ? undefined : filters.status,
      storeId: filters.scope === 'STORE' ? props.storeId : undefined,
      page: page.value,
      size: size.value
    })
    orders.items = data.items || []
    orders.total = data.total || 0
    orders.statusCounts = data.statusCounts || {}
  } catch (error) {
    orders.items = []
    orders.total = 0
    orders.error = error.message
  } finally {
    orders.loading = false
  }
}

function search() {
  page.value = 1
  loadOrders()
}

function resetFilters() {
  Object.assign(filters, { keyword: '', status: 'ALL', scope: 'STORE' })
  page.value = 1
  loadOrders()
}

function filterByStatus(status) {
  filters.status = status
  search()
}

async function openDetail(item) {
  detail.open = true
  detail.loading = true
  detail.error = ''
  detail.order = item
  try {
    detail.order = await props.client.order(item.id)
  } catch (error) {
    detail.error = error.message
  } finally {
    detail.loading = false
  }
}

async function refreshDetail() {
  if (!detail.order) {
    return
  }
  try {
    detail.order = await props.client.order(detail.order.id)
  } catch (error) {
    detail.error = error.message
  }
}

/**
 * 列表行只有汇总字段（没有明细与可退数量），直接开退货弹窗会是空表。
 * 这里先按订单 id 拉详情，拿到完整明细后再打开弹窗。
 */
async function openRefund(order) {
  refund.error = ''
  refund.submitting = false
  try {
    const full = await props.client.order(order.id)
    refund.order = full
    refund.open = true
  } catch (error) {
    emit('toast', `无法打开退货：${error.message || '订单详情加载失败'}。请先打开订单详情后重试`)
  }
}

async function submitRefund(body) {
  refund.submitting = true
  refund.error = ''
  try {
    const updated = await props.client.refund(refund.order.id, body)
    refund.open = false
    detail.order = updated
    detail.open = true
    emit('toast', `退货完成，退款 ${currency(updated.refunds.slice(-1)[0]?.amount || 0)}，订单状态 ${updated.statusLabel}`)
    await loadOrders()
  } catch (error) {
    refund.error = error.message
  } finally {
    refund.submitting = false
  }
}

function openCheckout(order) {
  checkout.order = order
  checkout.error = ''
  checkout.open = true
}

async function submitCheckout(payments) {
  checkout.submitting = true
  checkout.error = ''
  try {
    const updated = await props.client.checkout(checkout.order.id, payments)
    checkout.open = false
    detail.order = updated
    emit('toast', `收款成功：${updated.orderNo} · ${currency(updated.totalAmount)}`)
    await loadOrders()
  } catch (error) {
    checkout.error = error.message
  } finally {
    checkout.submitting = false
  }
}

onMounted(loadOrders)
watch(() => props.storeId, () => {
  if (filters.scope === 'STORE') {
    page.value = 1
    loadOrders()
  }
})
watch(() => workspace.registerId, () => {
  if (filters.scope === 'STORE') {
    loadOrders()
  }
})
</script>

<template>
  <section>
    <div class="pos-toolbar">
      <div class="pos-filter-row">
        <label class="pos-field is-wide">
          <span class="pos-field-label">关键词</span>
          <input
            v-model="filters.keyword"
            class="pos-input"
            type="search"
            placeholder="订单号 / 客户端单号 / 会员 / 门店"
            @keyup.enter="search"
          />
        </label>
        <label class="pos-field">
          <span class="pos-field-label">门店范围</span>
          <select v-model="filters.scope" class="pos-select" @change="search">
            <option value="STORE">当前门店</option>
            <option value="ALL">全部门店</option>
          </select>
        </label>
        <button class="pos-btn primary" type="button" @click="search">查询</button>
        <button class="pos-btn" type="button" @click="resetFilters">重置</button>
      </div>
      <span class="pos-muted" style="font-size: 11.5px;">
        {{ filters.scope === 'STORE' ? '当前门店订单' : '全部门店订单' }} · 共 {{ orders.total }} 单
      </span>
    </div>

    <div class="pos-status-tabs" role="tablist" aria-label="订单状态筛选">
      <button
        v-for="item in statusOptions"
        :key="item.value"
        class="pos-status-tab"
        :class="{ active: filters.status === item.value }"
        type="button"
        @click="filterByStatus(item.value)"
      >
        {{ item.label }}
        <em>{{ item.count }}</em>
      </button>
    </div>

    <StatusState v-if="orders.loading" state="loading" title="正在加载 POS 订单…" />
    <StatusState v-else-if="orders.error" state="error" :description="orders.error" @retry="loadOrders" />
    <StatusState
      v-else-if="!orders.items.length"
      state="empty"
      title="没有符合条件的订单"
      description="调整关键词、门店范围或状态筛选后重试。"
    />
    <template v-else>
      <div class="pos-table-wrap">
        <table class="pos-table" style="min-width: 1080px;">
          <thead>
            <tr>
              <th>订单号</th>
              <th>发生时间</th>
              <th>门店 / 收银台</th>
              <th>会员</th>
              <th>渠道</th>
              <th class="is-right">商品金额</th>
              <th class="is-right">优惠</th>
              <th class="is-right">应收</th>
              <th class="is-right">已退</th>
              <th>状态</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="order in orders.items" :key="order.id">
              <td>
                <button class="pos-link-btn" type="button" @click="openDetail(order)">
                  {{ order.orderNo }}
                </button>
                <span v-if="order.clientOrderNo" class="pos-cell-sub">离线 {{ order.clientOrderNo }}</span>
              </td>
              <td>{{ timeText(order.occurredAt) }}</td>
              <td>
                <span class="pos-cell-main">{{ order.storeName }}</span>
                <span class="pos-cell-sub">{{ order.registerId ? '收银台' : '未关联收银台' }}</span>
              </td>
              <td>{{ order.memberName || '散客' }}</td>
              <td>
                <span class="pos-badge" :class="order.offline ? 'copper' : 'info'">
                  {{ order.offline ? '离线补传' : (order.salesChannelLabel || order.salesChannel) }}
                </span>
              </td>
              <td class="is-right pos-num">{{ currency(order.subtotalAmount) }}</td>
              <td class="is-right pos-num pos-warn-text">
                -{{ currency(order.discountAmount + order.promotionDiscountAmount) }}
              </td>
              <td class="is-right pos-num">{{ currency(order.totalAmount) }}</td>
              <td class="is-right pos-num">{{ currency(order.refundedAmount) }}</td>
              <td>
                <StatusBadge :status="order.status" :label="order.statusLabel" :dictionary="POS_ORDER_STATUSES" />
              </td>
              <td class="is-right">
                <div class="pos-actions">
                  <button class="pos-link-btn" type="button" @click="openDetail(order)">详情</button>
                  <button
                    v-if="order.status === 'PENDING_PAYMENT' && permissionSet.has('crm:pos:checkout')"
                    class="pos-link-btn"
                    type="button"
                    @click="openCheckout(order)"
                  >收款</button>
                  <button
                    v-if="['PAID', 'PARTIALLY_REFUNDED'].includes(order.status) && permissionSet.has('crm:pos:refund')"
                    class="pos-link-btn"
                    type="button"
                    @click="openRefund(order)"
                  >退货</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :total="orders.total"
        :page="page"
        :size="size"
        @change="value => { page = value; loadOrders() }"
        @size-change="value => { size = value; page = 1; loadOrders() }"
      />
    </template>

    <DrawerShell
      v-if="detail.open"
      :title="detail.order?.orderNo || 'POS 订单详情'"
      :subtitle="detail.order ? `${detail.order.storeName} · ${timeText(detail.order.occurredAt)}` : ''"
      wide
      @close="detail.open = false"
    >
      <PosOrderDetail
        :order="detail.order"
        :loading="detail.loading"
        :error="detail.error"
        :refund-action="canRefund"
        :checkout-action="canCheckout"
        @retry="refreshDetail"
        @refund="openRefund"
        @checkout="openCheckout"
      />
    </DrawerShell>

    <RefundDialog
      v-if="refund.open && refund.order"
      :order="refund.order"
      :submitting="refund.submitting"
      :error="refund.error"
      @close="refund.open = false"
      @submit="submitRefund"
    />

    <CheckoutDialog
      v-if="checkout.open && checkout.order"
      :total="checkout.order.totalAmount"
      :submitting="checkout.submitting"
      :error="checkout.error"
      @close="checkout.open = false"
      @submit="submitCheckout"
    />
  </section>
</template>
