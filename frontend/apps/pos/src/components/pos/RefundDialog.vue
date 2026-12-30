<script setup>
import { computed, reactive } from 'vue'
import ModalShell from '../ModalShell.vue'
import { currency, quantity as formatQuantity, round2 } from '../../format'

const props = defineProps({
  order: { type: Object, required: true },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const refundableLines = computed(() => props.order.lines.filter(line =>
  round2(line.quantity - line.refundedQuantity) > 0))

const form = reactive({
  reason: '',
  refundNo: `RF-${Date.now().toString(36).toUpperCase()}`,
  quantities: Object.fromEntries(refundableLines.value.map(line => [
    line.id,
    round2(line.quantity - line.refundedQuantity)
  ]))
})

function refundableOf(line) {
  return round2(line.quantity - line.refundedQuantity)
}

function amountOf(line) {
  const qty = Number(form.quantities[line.id]) || 0
  const refundable = refundableOf(line)
  const remaining = round2(line.netAmount - line.refundedAmount)
  if (qty <= 0) {
    return 0
  }
  if (Math.abs(qty - refundable) < 0.0001) {
    return remaining
  }
  return round2(remaining * qty / refundable)
}

const refundTotal = computed(() => round2(refundableLines.value.reduce(
  (sum, line) => sum + amountOf(line), 0)))

const valid = computed(() =>
  form.reason.trim().length > 0
  && refundTotal.value > 0
  && refundableLines.value.every(line => {
    const qty = Number(form.quantities[line.id]) || 0
    return qty >= 0 && qty <= refundableOf(line)
  }))

function submit() {
  if (!valid.value || props.submitting) {
    return
  }
  emit('submit', {
    refundNo: form.refundNo,
    reason: form.reason.trim(),
    lines: refundableLines.value
      .filter(line => Number(form.quantities[line.id]) > 0)
      .map(line => ({ orderLineId: line.id, quantity: Number(form.quantities[line.id]) }))
  })
}
</script>

<template>
  <ModalShell
    title="退货冲正"
    :subtitle="`${order.orderNo} · 已支付 ${currency(order.paidAmount)} · 已退 ${currency(order.refundedAmount)}`"
    width="760px"
    @close="emit('close')"
  >
    <div class="pos-refund-tip">
      退款金额按行净额（含促销分摊）计算，累计不超过已支付金额与可退数量；退款后恢复门店库存并冲减销量。
    </div>

    <table class="pos-table pos-refund-table">
      <thead>
        <tr>
          <th>商品</th>
          <th class="is-right">可退数量</th>
          <th class="is-right">行净额</th>
          <th class="is-right">本次退货</th>
          <th class="is-right">退款金额</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="line in refundableLines" :key="line.id">
          <td>
            <span class="pos-cell-main">{{ line.skuName }}</span>
            <span class="pos-cell-sub">{{ line.skuCode }} · 单价 {{ currency(line.unitPrice) }}</span>
          </td>
          <td class="is-right pos-num">{{ formatQuantity(refundableOf(line)) }}</td>
          <td class="is-right pos-num">{{ currency(line.netAmount - line.refundedAmount) }}</td>
          <td class="is-right">
            <input
              v-model.number="form.quantities[line.id]"
              class="pos-input pos-qty-input"
              type="number"
              min="0"
              :max="refundableOf(line)"
              step="1"
              :aria-label="`${line.skuName} 退货数量`"
            />
          </td>
          <td class="is-right pos-num">{{ currency(amountOf(line)) }}</td>
        </tr>
      </tbody>
    </table>

    <div class="pos-form-grid" style="margin-top: 14px;">
      <label class="pos-field">
        <span class="pos-field-label">退款单号（幂等）</span>
        <input v-model="form.refundNo" class="pos-input" type="text" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">退款合计</span>
        <strong class="pos-refund-total">{{ currency(refundTotal) }}</strong>
      </label>
      <label class="pos-field span-2">
        <span class="pos-field-label">退货原因 *</span>
        <input v-model="form.reason" class="pos-input" type="text" placeholder="如：尺码不合适 / 包装破损 / 顾客取消" />
      </label>
    </div>
    <p v-if="!valid" class="pos-hint pos-warn-text">
      请填写退货原因，并确保至少一行退货数量大于 0 且不超过可退数量。
    </p>
    <p v-if="error" class="pos-error">{{ error }}</p>

    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">退款按支付顺序冲减，恢复库存与销量</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn danger" type="button" :disabled="!valid || submitting" @click="submit">
          {{ submitting ? '退货中…' : `确认退货 ${currency(refundTotal)}` }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
