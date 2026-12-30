<script setup>
import { reactive } from 'vue'
import ModalShell from '../ModalShell.vue'
import { today } from '../../format'

const props = defineProps({
  storeName: { type: String, default: '' },
  error: { type: String, default: '' },
  submitting: { type: Boolean, default: false }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  businessDate: today(),
  countedCash: 0,
  remark: ''
})

function submit() {
  emit('submit', {
    businessDate: form.businessDate,
    countedCash: Number(form.countedCash) || 0,
    remark: form.remark.trim()
  })
}
</script>

<template>
  <ModalShell
    title="门店日结"
    :subtitle="`${storeName} · 同一营业日仅允许一次日结`"
    @close="emit('close')"
  >
    <div class="pos-form-grid">
      <label class="pos-field">
        <span class="pos-field-label">营业日</span>
        <input v-model="form.businessDate" class="pos-input" type="date" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">现金实点（元）</span>
        <input v-model.number="form.countedCash" class="pos-input" type="number" min="0" step="0.01" />
      </label>
      <label class="pos-field span-2">
        <span class="pos-field-label">备注</span>
        <input v-model="form.remark" class="pos-input" type="text" placeholder="日结说明" />
      </label>
    </div>
    <p class="pos-hint">
      日结汇总当日已支付订单、促销优惠、退款、现金与非现金收款，并与班次备用金合并计算长短款；重复日结返回 409。
    </p>
    <p v-if="error" class="pos-error">{{ error }}</p>
    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">日结完成后可在班次与订单中追溯明细</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '日结中…' : '确认日结' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
