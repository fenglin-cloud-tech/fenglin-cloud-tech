<script setup>
import { computed, reactive } from 'vue'
import { currency, today } from '../../format'

const props = defineProps({
  order: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const outstanding = computed(() => Number(props.order?.outstandingAmount || 0))

const form = reactive({
  paymentNo: `PAY-${Date.now().toString().slice(-8)}`,
  amount: outstanding.value,
  paidAt: today(),
  method: 'BANK_TRANSFER',
  remark: ''
})

function submit() {
  if (!Number(form.amount)) {
    return
  }
  emit('submit', {
    paymentNo: form.paymentNo.trim(),
    amount: Number(form.amount),
    paidAt: form.paidAt,
    method: form.method,
    remark: form.remark
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(560px, 96vw);" role="dialog" aria-modal="true" aria-label="登记回款">
      <header class="crm-drawer-head">
        <div>
          <h2>登记回款</h2>
          <p class="crm-drawer-sub">{{ order?.no }} · {{ order?.accountName }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <div class="crm-field">
            <span class="crm-field-label">订单金额 / 待回款</span>
            <strong class="crm-stat-value is-currency">
              {{ currency(order?.amount) }} / {{ currency(outstanding) }}
            </strong>
          </div>
          <label class="crm-field">
            <span class="crm-field-label">回款单号</span>
            <input v-model="form.paymentNo" class="crm-input" aria-label="回款单号" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">回款金额（元）*</span>
            <input v-model.number="form.amount" class="crm-input" type="number" min="0" aria-label="回款金额" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">回款日期</span>
            <input v-model="form.paidAt" class="crm-input" type="date" aria-label="回款日期" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">回款方式</span>
            <select v-model="form.method" class="crm-select" aria-label="回款方式">
              <option value="BANK_TRANSFER">银行转账</option>
              <option value="CHECK">支票</option>
              <option value="ONLINE">在线支付</option>
              <option value="CASH">现金</option>
              <option value="OTHER">其他</option>
            </select>
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">备注</span>
            <input v-model="form.remark" class="crm-input" aria-label="回款备注" />
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">回款登记后按累计金额自动更新回款状态（未回款 / 部分回款 / 已回款）。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn copper" type="button" :disabled="submitting || !Number(form.amount)" @click="submit">
          {{ submitting ? '提交中…' : '确认回款' }}
        </button>
      </footer>
    </div>
  </div>
</template>
