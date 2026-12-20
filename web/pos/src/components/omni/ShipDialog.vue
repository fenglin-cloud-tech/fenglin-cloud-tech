<script setup>
import { reactive } from 'vue'
import ModalShell from '../ModalShell.vue'

const props = defineProps({
  fulfillment: { type: Object, required: true },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  carrier: '顺丰速运',
  trackingNo: ''
})

function submit() {
  emit('submit', {
    carrier: form.carrier.trim(),
    trackingNo: form.trackingNo.trim()
  })
}
</script>

<template>
  <ModalShell
    title="履约发货"
    :subtitle="`${fulfillment.fulfillmentNo} · ${fulfillment.storeName} · ${fulfillment.lines.length} 行`"
    @close="emit('close')"
  >
    <div class="pos-form-grid">
      <label class="pos-field">
        <span class="pos-field-label">承运商</span>
        <input v-model="form.carrier" class="pos-input" type="text" placeholder="如：顺丰速运" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">运单号</span>
        <input v-model="form.trackingNo" class="pos-input" type="text" placeholder="留空则自动生成" />
      </label>
    </div>
    <p class="pos-hint">发货后将预留库存转为已售，全部订单行履约完成后订单置为已完成并投递一次事件。</p>
    <p v-if="error" class="pos-error">{{ error }}</p>
    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">自提履约单请走「备货完成 + 自提核销」流程</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '发货中…' : '确认发货' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
