<script setup>
import { reactive } from 'vue'
import { PAYMENT_TERMS } from '../../constants'
import { currency, addDays, today } from '../../format'

const props = defineProps({
  quote: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  paymentTerms: 'NET_60',
  startDate: today(),
  endDate: addDays(today(), 365),
  remark: ''
})

function submit() {
  emit('submit', { ...form })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="max-width: 520px;" role="dialog" aria-modal="true" aria-label="报价转合同">
      <header class="crm-drawer-head">
        <div>
          <h2>转销售合同</h2>
          <p class="crm-drawer-sub">{{ quote?.no }} · {{ quote?.accountName }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-stat" style="margin-bottom: 14px;">
          <span class="crm-stat-label">合同金额（含税）</span>
          <strong class="crm-stat-value is-currency">{{ currency(quote?.amount) }}</strong>
        </div>
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">付款条件</span>
            <select v-model="form.paymentTerms" class="crm-select" aria-label="付款条件">
              <option v-for="item in PAYMENT_TERMS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">生效日期</span>
            <input v-model="form.startDate" class="crm-input" type="date" aria-label="生效日期" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">到期日期</span>
            <input v-model="form.endDate" class="crm-input" type="date" aria-label="到期日期" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">合同备注</span>
            <textarea v-model="form.remark" class="crm-textarea" aria-label="合同备注"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">转合同后报价状态变为「已转合同」，合同进入待签署状态。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn copper" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '生成中…' : '生成销售合同' }}
        </button>
      </footer>
    </div>
  </div>
</template>
