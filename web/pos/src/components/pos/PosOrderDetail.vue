<script setup>
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { POS_ORDER_STATUSES, PAYMENT_STATUSES } from '../../constants'
import { currency, quantity as formatQuantity, timeText } from '../../format'

const props = defineProps({
  order: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  refundAction: { type: Object, default: () => ({ visible: false, allowed: false, reason: '' }) },
  checkoutAction: { type: Object, default: () => ({ visible: false, allowed: false, reason: '' }) }
})

const emit = defineEmits(['retry', 'refund', 'checkout'])
</script>

<template>
  <div>
    <StatusState v-if="loading" state="loading" title="正在加载订单详情…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <div v-else-if="order" class="pos-stack">
      <div class="pos-order-facts">
        <div class="pos-fact">
          <span>订单状态</span>
          <StatusBadge :status="order.status" :label="order.statusLabel" :dictionary="POS_ORDER_STATUSES" />
        </div>
        <div class="pos-fact"><span>发生时间</span><b>{{ timeText(order.occurredAt) }}</b></div>
        <div class="pos-fact"><span>门店</span><b>{{ order.storeName }}</b></div>
        <div class="pos-fact"><span>渠道</span><b>{{ order.salesChannelLabel || order.salesChannel }}</b></div>
        <div class="pos-fact"><span>会员</span><b>{{ order.memberName || '散客' }}</b></div>
        <div class="pos-fact"><span>客户端单号</span><b>{{ order.clientOrderNo || '—' }}</b></div>
        <div class="pos-fact"><span>应收</span><b>{{ currency(order.totalAmount) }}</b></div>
        <div class="pos-fact"><span>已收 / 已退</span><b>{{ currency(order.paidAmount) }} / {{ currency(order.refundedAmount) }}</b></div>
      </div>

      <div class="pos-card">
        <div class="pos-card-head">
          <div class="pos-card-title">商品明细 <em>{{ order.lines.length }} 行</em></div>
          <div class="pos-actions">
            <button
              v-if="checkoutAction.visible"
              class="pos-btn small"
              type="button"
              :disabled="!checkoutAction.allowed"
              :title="checkoutAction.reason"
              @click="emit('checkout', order)"
            >收款</button>
            <button
              v-if="refundAction.visible"
              class="pos-btn danger small"
              type="button"
              :disabled="!refundAction.allowed"
              :title="refundAction.reason"
              @click="emit('refund', order)"
            >退货冲正</button>
          </div>
        </div>
        <div class="pos-card-body">
          <div class="pos-table-wrap" style="box-shadow: none;">
            <table class="pos-table" style="min-width: 760px;">
              <thead>
                <tr>
                  <th>商品</th>
                  <th class="is-right">数量</th>
                  <th class="is-right">成交价</th>
                  <th class="is-right">行金额</th>
                  <th class="is-right">促销/手工优惠</th>
                  <th class="is-right">净额</th>
                  <th class="is-right">已退数量</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="line in order.lines" :key="line.id">
                  <td>
                    <span class="pos-cell-main">{{ line.skuName }}</span>
                    <span class="pos-cell-sub">{{ line.skuCode }}</span>
                  </td>
                  <td class="is-right pos-num">{{ formatQuantity(line.quantity) }}</td>
                  <td class="is-right pos-num">{{ currency(line.unitPrice) }}</td>
                  <td class="is-right pos-num">{{ currency(line.lineAmount) }}</td>
                  <td class="is-right pos-num pos-warn-text">
                    -{{ currency(line.promotionDiscountAmount + line.discountAmount) }}
                  </td>
                  <td class="is-right pos-num">{{ currency(line.netAmount) }}</td>
                  <td class="is-right pos-num">{{ formatQuantity(line.refundedQuantity) }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <div v-if="order.lines.some(line => line.allocations?.length)" class="pos-alloc-list">
            <span class="pos-field-label">优惠分摊明细</span>
            <div v-for="line in order.lines.filter(item => item.allocations?.length)" :key="`alloc-${line.id}`" class="pos-alloc-row">
              <span class="pos-cell-main">{{ line.skuName }}</span>
              <span v-for="item in line.allocations" :key="`${item.campaignId}-${item.ruleId}`" class="pos-chip">
                {{ item.campaignName }} -{{ currency(item.discountAmount) }}
              </span>
            </div>
          </div>
        </div>
      </div>

      <div class="pos-card">
        <div class="pos-card-head">
          <div class="pos-card-title">支付记录 <em>{{ order.payments.length }} 笔</em></div>
        </div>
        <div class="pos-card-body">
          <StatusState v-if="!order.payments.length" state="empty" title="尚未支付" description="该订单为待支付状态。" />
          <table v-else class="pos-table">
            <thead>
              <tr>
                <th>支付单号</th>
                <th>方式</th>
                <th>渠道流水</th>
                <th>支付时间</th>
                <th class="is-right">金额</th>
                <th class="is-right">已退</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="payment in order.payments" :key="payment.id">
                <td class="pos-num">{{ payment.paymentNo }}</td>
                <td>{{ payment.methodLabel || payment.method }}</td>
                <td class="pos-num">{{ payment.transactionNo || '—' }}</td>
                <td>{{ timeText(payment.paidAt) }}</td>
                <td class="is-right pos-num">{{ currency(payment.amount) }}</td>
                <td class="is-right pos-num">{{ currency(payment.refundedAmount) }}</td>
                <td>
                  <StatusBadge :status="payment.status" :label="payment.statusLabel" :dictionary="PAYMENT_STATUSES" />
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="pos-card">
        <div class="pos-card-head">
          <div class="pos-card-title">退货记录 <em>{{ order.refunds.length }} 笔</em></div>
        </div>
        <div class="pos-card-body">
          <StatusState v-if="!order.refunds.length" state="empty" title="暂无退货" />
          <div v-for="refund in order.refunds" :key="refund.id" class="pos-refund-block">
            <div class="pos-refund-head">
              <div>
                <strong>{{ refund.refundNo }}</strong>
                <span class="pos-cell-sub">{{ timeText(refund.refundedAt) }} · {{ refund.operatorName || '—' }} · {{ refund.reason }}</span>
              </div>
              <b class="pos-danger-text">-{{ currency(refund.amount) }}</b>
            </div>
            <table class="pos-table">
              <thead>
                <tr>
                  <th>商品</th>
                  <th class="is-right">数量</th>
                  <th class="is-right">退款金额</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="line in refund.lines" :key="line.id">
                  <td>{{ line.skuName }} <span class="pos-cell-sub">{{ line.skuCode }}</span></td>
                  <td class="is-right pos-num">{{ formatQuantity(line.quantity) }}</td>
                  <td class="is-right pos-num">{{ currency(line.amount) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
