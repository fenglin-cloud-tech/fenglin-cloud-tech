<script setup>
import { computed } from 'vue'
import ModalShell from '../ModalShell.vue'
import StatusBadge from '../StatusBadge.vue'
import { POS_ORDER_STATUSES } from '../../constants'
import { currency, quantity, timeText } from '../../format'

const props = defineProps({
  order: { type: Object, required: true }
})

const emit = defineEmits(['close', 'continue', 'view-order'])

const promotionTotal = computed(() => Number(props.order.promotionDiscountAmount || 0))
</script>

<template>
  <ModalShell
    title="收款成功"
    :subtitle="`${order.orderNo} · ${order.storeName || ''}`"
    width="680px"
    @close="emit('close')"
  >
    <div class="pos-receipt-head">
      <div>
        <span class="pos-receipt-label">订单号</span>
        <strong class="pos-receipt-no">{{ order.orderNo }}</strong>
        <div class="pos-receipt-meta">
          {{ timeText(order.occurredAt || order.paidAt) }} ·
          {{ order.salesChannelLabel || order.salesChannel }} ·
          {{ order.registerId ? '收银台已关联' : '未关联收银台' }}
        </div>
      </div>
      <div class="pos-receipt-status">
        <StatusBadge :status="order.status" :label="order.statusLabel" :dictionary="POS_ORDER_STATUSES" />
        <span v-if="order.offline" class="pos-badge copper">离线补传</span>
      </div>
    </div>

    <table class="pos-table pos-receipt-lines">
      <thead>
        <tr>
          <th>商品</th>
          <th class="is-right">数量</th>
          <th class="is-right">成交价</th>
          <th class="is-right">优惠</th>
          <th class="is-right">净额</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="line in order.lines" :key="line.id || line.skuCode">
          <td>
            <span class="pos-cell-main">{{ line.skuName }}</span>
            <span class="pos-cell-sub">{{ line.skuCode }}</span>
          </td>
          <td class="is-right pos-num">{{ quantity(line.quantity) }}</td>
          <td class="is-right pos-num">{{ currency(line.unitPrice) }}</td>
          <td class="is-right pos-num pos-warn-text">
            {{ (line.promotionDiscountAmount + line.discountAmount) > 0
              ? `-${currency(line.promotionDiscountAmount + line.discountAmount)}` : '—' }}
          </td>
          <td class="is-right pos-num">{{ currency(line.netAmount) }}</td>
        </tr>
      </tbody>
    </table>

    <div class="pos-receipt-totals">
      <div><span>商品金额</span><b>{{ currency(order.subtotalAmount) }}</b></div>
      <div><span>促销优惠</span><b class="pos-warn-text">-{{ currency(promotionTotal) }}</b></div>
      <div><span>手工优惠</span><b class="pos-warn-text">-{{ currency(order.discountAmount) }}</b></div>
      <div class="is-grand"><span>应收合计</span><b>{{ currency(order.totalAmount) }}</b></div>
      <div><span>已收</span><b class="pos-ok-text">{{ currency(order.paidAmount) }}</b></div>
      <div v-if="order.refundedAmount"><span>已退</span><b class="pos-danger-text">{{ currency(order.refundedAmount) }}</b></div>
    </div>

    <div class="pos-receipt-payments">
      <span class="pos-field-label">支付明细</span>
      <div v-for="payment in order.payments" :key="payment.id || payment.paymentNo" class="pos-receipt-pay">
        <span>{{ payment.methodLabel || payment.method }}</span>
        <code>{{ payment.paymentNo }}</code>
        <code v-if="payment.transactionNo">{{ payment.transactionNo }}</code>
        <b>{{ currency(payment.amount) }}</b>
      </div>
    </div>

    <div v-if="order.lines.some(line => line.allocations?.length)" class="pos-receipt-allocations">
      <span class="pos-field-label">优惠分摊</span>
      <div v-for="line in order.lines.filter(item => item.allocations?.length)" :key="line.id" class="pos-receipt-alloc">
        <span>{{ line.skuName }}</span>
        <span v-for="allocation in line.allocations" :key="`${line.id}-${allocation.campaignId}-${allocation.ruleId}`" class="pos-chip">
          {{ allocation.campaignName }} -{{ currency(allocation.discountAmount) }}
        </span>
      </div>
    </div>

    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">
        {{ order.payments?.length || 0 }} 笔支付 · {{ order.lines.length }} 行商品 · 库存已扣减
      </span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('view-order')">查看订单</button>
        <button class="pos-btn primary" type="button" @click="emit('continue')">继续开单</button>
      </div>
    </template>
  </ModalShell>
</template>
