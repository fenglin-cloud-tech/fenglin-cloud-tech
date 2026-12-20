<script setup>
import { computed, reactive } from 'vue'
import ModalShell from '../ModalShell.vue'
import { currency, round2 } from '../../format'

const props = defineProps({
  shift: { type: Object, required: true },
  error: { type: String, default: '' },
  submitting: { type: Boolean, default: false }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  countedCash: Number(props.shift.expectedCash || 0),
  remark: ''
})

const difference = computed(() => round2((Number(form.countedCash) || 0) - Number(props.shift.expectedCash || 0)))

function submit() {
  emit('submit', {
    countedCash: Number(form.countedCash) || 0,
    remark: form.remark.trim()
  })
}
</script>

<template>
  <ModalShell
    title="交班"
    :subtitle="`${shift.shiftNo} · ${shift.registerNo} · ${shift.cashierName || '当前收银员'}`"
    @close="emit('close')"
  >
    <div class="pos-facts">
      <div class="pos-fact">
        <span>备用金</span>
        <b>{{ currency(shift.openingCash) }}</b>
      </div>
      <div class="pos-fact">
        <span>现金销售</span>
        <b>{{ currency(shift.cashSales) }}</b>
      </div>
      <div class="pos-fact">
        <span>现金退款</span>
        <b>{{ currency(shift.cashRefunds) }}</b>
      </div>
      <div class="pos-fact is-accent">
        <span>应缴现金</span>
        <b>{{ currency(shift.expectedCash) }}</b>
      </div>
      <div class="pos-fact">
        <span>班次订单</span>
        <b>{{ shift.orderCount }}</b>
      </div>
      <div class="pos-fact">
        <span>开班时间</span>
        <b>{{ shift.openedAt }}</b>
      </div>
    </div>

    <div class="pos-form-grid">
      <label class="pos-field">
        <span class="pos-field-label">实点现金（元）</span>
        <input v-model.number="form.countedCash" class="pos-input" type="number" min="0" step="0.01" />
      </label>
      <div class="pos-field">
        <span class="pos-field-label">长短款</span>
        <strong class="pos-diff" :class="difference === 0 ? 'pos-ok-text' : (difference > 0 ? 'pos-warn-text' : 'pos-danger-text')">
          {{ currency(difference) }}
        </strong>
      </div>
      <label class="pos-field span-2">
        <span class="pos-field-label">备注</span>
        <input v-model="form.remark" class="pos-input" type="text" placeholder="长短款原因 / 交接说明" />
      </label>
    </div>
    <p v-if="error" class="pos-error">{{ error }}</p>
    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">应缴现金 = 备用金 + 现金销售 − 现金退款</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '交班中…' : '确认交班' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
