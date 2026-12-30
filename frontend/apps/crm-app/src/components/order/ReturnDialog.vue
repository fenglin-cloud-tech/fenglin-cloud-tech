<script setup>
import { reactive } from 'vue'
import { currency } from '../../format'

const props = defineProps({
  order: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  reason: '',
  quantity: 1,
  amount: Number(props.order?.amount || 0),
  note: ''
})

function submit() {
  if (!form.reason.trim()) {
    return
  }
  emit('submit', {
    reason: form.reason,
    quantity: Number(form.quantity || 1),
    amount: Number(form.amount || 0),
    note: form.note
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(560px, 96vw);" role="dialog" aria-modal="true" aria-label="发起退货">
      <header class="crm-drawer-head">
        <div>
          <h2>发起退货</h2>
          <p class="crm-drawer-sub">{{ order?.no }} · {{ order?.accountName }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-stat" style="margin-bottom: 14px;">
          <span class="crm-stat-label">订单含税金额</span>
          <strong class="crm-stat-value is-currency">{{ currency(order?.amount) }}</strong>
        </div>
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">退货原因 *</span>
            <textarea v-model="form.reason" class="crm-textarea" aria-label="退货原因" placeholder="请说明退货原因与责任归属"></textarea>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">退货数量</span>
            <input v-model.number="form.quantity" class="crm-input" type="number" min="1" aria-label="退货数量" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">退款金额（元）</span>
            <input v-model.number="form.amount" class="crm-input" type="number" min="0" aria-label="退款金额" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">处理备注</span>
            <input v-model="form.note" class="crm-input" aria-label="退货备注" />
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">退货提交后订单状态更新为「已退货」，退款金额进入财务退款流程。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn danger" type="button" :disabled="submitting || !form.reason.trim()" @click="submit">
          {{ submitting ? '提交中…' : '确认退货' }}
        </button>
      </footer>
    </div>
  </div>
</template>
