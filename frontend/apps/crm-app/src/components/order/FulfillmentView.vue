<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { compactCurrency, currency, dateText, timeText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  summary: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['retry', 'view'])

const inTransit = computed(() => props.items.filter(item => item.status === 'SHIPPED'))
const returns = computed(() => props.items
  .flatMap(item => (item.returns || []).map(record => ({ ...record, order: item })))
  .sort((a, b) => String(b.at).localeCompare(String(a.at))))
const receivables = computed(() => props.items
  .filter(item => ['UNPAID', 'PARTIALLY_PAID'].includes(item.paymentStatus))
  .sort((a, b) => String(b.outstandingAmount).localeCompare(String(a.outstandingAmount))))
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat">
        <span class="crm-stat-label">待确认 / 待发货</span>
        <strong class="crm-stat-value">{{ summary.pendingConfirm + summary.confirmed }}</strong>
        <div class="crm-stat-foot"><span>待确认 {{ summary.pendingConfirm }}</span><span class="crm-muted">已确认 {{ summary.confirmed }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">在途 / 待签收</span>
        <strong class="crm-stat-value">{{ summary.shipping }}</strong>
        <div class="crm-stat-foot"><span>已签收</span><span class="crm-ok-text">{{ summary.received }} 单</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已完成</span>
        <strong class="crm-stat-value">{{ summary.completed }}</strong>
        <div class="crm-stat-foot"><span>已退货</span><span class="crm-danger-text">{{ summary.returned }} 单</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">待回款金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.outstandingAmount) }}</strong>
        <div class="crm-stat-foot"><span>逾期订单</span><span class="crm-danger-text">{{ summary.overdue }} 单</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">回款完成率</span>
        <strong class="crm-stat-value">{{ summary.totalAmount ? Math.round((summary.paidAmount / summary.totalAmount) * 100) : 0 }}%</strong>
        <div class="crm-stat-foot"><span>已回款</span><span class="crm-ok-text">{{ compactCurrency(summary.paidAmount) }}</span></div>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在汇总履约数据…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else>
      <div class="crm-card" style="margin-bottom: 16px;">
        <div class="crm-card-head">
          <div class="crm-card-title">在途发货 <em>{{ inTransit.length }} 单</em></div>
          <span class="crm-muted" style="font-size: 11px;">承运商 / 运单号 / 预计交付</span>
        </div>
        <div class="crm-card-body">
          <div v-if="inTransit.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 760px;">
              <thead>
                <tr>
                  <th>订单</th>
                  <th>客户</th>
                  <th>承运商 / 运单号</th>
                  <th>发货时间</th>
                  <th>预计交付</th>
                  <th>回款状态</th>
                  <th class="is-right">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in inTransit" :key="item.id">
                  <td>
                    <span class="crm-cell-main">{{ item.no }}</span>
                    <span class="crm-cell-sub">{{ item.owner || '—' }}</span>
                  </td>
                  <td>{{ item.accountName }}</td>
                  <td>
                    <span class="crm-cell-main" style="font-weight: 500;">{{ item.latestShipment?.carrier || '—' }}</span>
                    <span class="crm-cell-sub">{{ item.latestShipment?.trackingNo || '—' }}</span>
                  </td>
                  <td>{{ timeText(item.latestShipment?.shippedAt) }}</td>
                  <td>{{ dateText(item.expectedDeliveryDate) }}</td>
                  <td><StatusBadge kind="payment" :value="item.paymentStatus" /></td>
                  <td class="is-right">
                    <button class="crm-link-btn" type="button" @click="emit('view', item)">详情</button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无在途发货订单。</p>
        </div>
      </div>

      <div class="crm-card" style="margin-bottom: 16px;">
        <div class="crm-card-head">
          <div class="crm-card-title">退货记录 <em>{{ returns.length }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">原因 / 退款金额 / 处理状态</span>
        </div>
        <div class="crm-card-body">
          <div v-if="returns.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 720px;">
              <thead>
                <tr>
                  <th>退货单</th>
                  <th>订单 / 客户</th>
                  <th>原因</th>
                  <th class="is-right">退款金额</th>
                  <th>状态</th>
                  <th>时间</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="record in returns" :key="record.id">
                  <td class="crm-num">{{ record.no }}</td>
                  <td>
                    <span class="crm-cell-main" style="font-weight: 500;">{{ record.order.no }}</span>
                    <span class="crm-cell-sub">{{ record.order.accountName }}</span>
                  </td>
                  <td>{{ record.reason }}</td>
                  <td class="is-right crm-num">{{ currency(record.amount) }}</td>
                  <td><StatusBadge kind="return" :value="record.status" /></td>
                  <td>{{ timeText(record.at) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无退货记录。</p>
        </div>
      </div>

      <div class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">回款与发票 <em>{{ receivables.length }} 单</em></div>
          <span class="crm-muted" style="font-size: 11px;">待回款 / 逾期 / 发票关联</span>
        </div>
        <div class="crm-card-body">
          <div v-if="receivables.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 760px;">
              <thead>
                <tr>
                  <th>订单</th>
                  <th>客户</th>
                  <th>回款状态</th>
                  <th class="is-right">订单金额</th>
                  <th class="is-right">已回款</th>
                  <th class="is-right">待回款</th>
                  <th class="is-right">发票</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in receivables" :key="item.id">
                  <td>
                    <button class="crm-link-btn" type="button" @click="emit('view', item)">
                      <span class="crm-cell-main">{{ item.no }}</span>
                    </button>
                    <span class="crm-cell-sub">{{ item.owner || '—' }}</span>
                  </td>
                  <td>{{ item.accountName }}</td>
                  <td><StatusBadge kind="payment" :value="item.paymentStatus" /></td>
                  <td class="is-right crm-num">{{ currency(item.amount) }}</td>
                  <td class="is-right crm-num">{{ currency(item.paidAmount) }}</td>
                  <td class="is-right crm-num">{{ currency(item.outstandingAmount) }}</td>
                  <td class="is-right">{{ item.invoiceCount }} 张</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">全部订单已完成回款。</p>
        </div>
      </div>
    </template>
  </section>
</template>
