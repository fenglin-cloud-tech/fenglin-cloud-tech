<script setup>
import { computed, reactive } from 'vue'
import ModalShell from '../ModalShell.vue'
import { PAYMENT_METHODS } from '../../constants'
import { currency, round2 } from '../../format'

const props = defineProps({
  total: { type: Number, default: 0 },
  offline: { type: Boolean, default: false },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const state = reactive({
  payments: [{ method: 'WECHAT', amount: round2(props.total), transactionNo: '' }]
})

const sum = computed(() => round2(state.payments.reduce(
  (total, payment) => total + (Number(payment.amount) || 0), 0)))
const remaining = computed(() => round2(round2(props.total) - sum.value))
const valid = computed(() =>
  state.payments.length > 0
  && state.payments.every(payment => payment.method && Number(payment.amount) > 0)
  && Math.abs(remaining.value) < 0.011)

function setSingle(method) {
  state.payments = [{ method, amount: round2(props.total), transactionNo: '' }]
}

function addSplit() {
  state.payments.push({ method: 'ALIPAY', amount: 0, transactionNo: '' })
}

function fillRemaining(index) {
  const payment = state.payments[index]
  const others = round2(state.payments.reduce(
    (total, item, order) => total + (order === index ? 0 : (Number(item.amount) || 0)), 0))
  payment.amount = Math.max(0, round2(round2(props.total) - others))
}

function removePayment(index) {
  if (state.payments.length <= 1) {
    return
  }
  state.payments.splice(index, 1)
}

function submit() {
  if (!valid.value || props.submitting) {
    return
  }
  emit('submit', state.payments.map(payment => ({
    method: payment.method,
    amount: round2(payment.amount),
    transactionNo: payment.transactionNo.trim() || undefined
  })))
}
</script>

<template>
  <ModalShell
    title="聚合支付"
    :subtitle="offline ? '离线补传 · clientOrderNo 幂等' : '支付合计必须等于订单应收'"
    width="680px"
    @close="emit('close')"
  >
    <div class="pos-pay-total">
      <span>订单应收</span>
      <b>{{ currency(total) }}</b>
    </div>

    <div class="pos-quick-pay">
      <button
        v-for="method in PAYMENT_METHODS"
        :key="method.value"
        class="pos-quick-btn"
        type="button"
        @click="setSingle(method.value)"
      >{{ method.label }}</button>
      <button class="pos-quick-btn is-split" type="button" @click="addSplit">＋ 组合支付</button>
    </div>

    <div class="pos-pay-list">
      <div v-for="(payment, index) in state.payments" :key="index" class="pos-pay-row">
        <select v-model="payment.method" class="pos-select" :aria-label="`第 ${index + 1} 笔支付方式`" data-test="pay-method">
          <option v-for="method in PAYMENT_METHODS" :key="method.value" :value="method.value">
            {{ method.label }}
          </option>
        </select>
        <input
          v-model.number="payment.amount"
          class="pos-input"
          type="number"
          min="0"
          step="0.01"
          :aria-label="`第 ${index + 1} 笔支付金额`"
          data-test="pay-amount"
        />
        <input
          v-model="payment.transactionNo"
          class="pos-input"
          type="text"
          placeholder="渠道流水号（可选）"
          :aria-label="`第 ${index + 1} 笔渠道流水`"
        />
        <button class="pos-link-btn" type="button" @click="fillRemaining(index)">补齐</button>
        <button
          class="pos-link-btn"
          type="button"
          :disabled="state.payments.length <= 1"
          @click="removePayment(index)"
        >删除</button>
      </div>
    </div>

    <div class="pos-pay-summary">
      <span>已录入 <b>{{ currency(sum) }}</b></span>
      <span>
        待分配
        <b :class="Math.abs(remaining) < 0.011 ? 'pos-ok-text' : 'pos-warn-text'">{{ currency(remaining) }}</b>
      </span>
    </div>
    <p v-if="!valid" class="pos-hint pos-warn-text">
      支付合计需与应收一致，且每笔金额大于 0；重复渠道流水将被后端拒绝（409）。
    </p>
    <p v-if="error" class="pos-error">{{ error }}</p>

    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">
        {{ offline ? '恢复网络后按 clientOrderNo 幂等补传，不重复扣库存' : '支付成功即扣减预留库存并投递 fl.crm.pos.order.paid.v1' }}
      </span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="pos-btn primary"
          type="button"
          :disabled="!valid || submitting"
          data-test="checkout-submit"
          @click="submit"
        >{{ submitting ? '收款中…' : '确认收款' }}</button>
      </div>
    </template>
  </ModalShell>
</template>
