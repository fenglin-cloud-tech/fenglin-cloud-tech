<script setup>
import { computed, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'

const props = defineProps({
  payment: { type: Object, required: true },
  invoices: { type: Array, default: () => [] },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'saved'])

const candidates = computed(() => props.invoices.filter(item =>
  item.supplierId === props.payment.supplierId
  && item.status !== 'DRAFT'
  && item.status !== 'VOID'
  && Number(item.outstanding) > 0))

const invoiceId = ref(candidates.value[0]?.id || '')
const amount = ref(Math.min(props.payment.remaining, candidates.value[0]?.outstanding || props.payment.remaining))
const localError = ref('')

const selected = computed(() => candidates.value.find(item => item.id === invoiceId.value) || null)

function onInvoiceChange() {
  amount.value = Math.min(props.payment.remaining, selected.value?.outstanding || props.payment.remaining)
}

async function submit() {
  localError.value = ''
  if (!selected.value) {
    localError.value = '请选择需要核销的采购发票'
    return
  }
  const value = Number(amount.value)
  if (value <= 0) {
    localError.value = '核销金额必须大于零'
    return
  }
  if (value > props.payment.remaining) {
    localError.value = `核销金额不能超过付款单剩余 ${money(props.payment.remaining)} 元`
    return
  }
  if (value > selected.value.outstanding) {
    localError.value = `发票 ${selected.value.no} 剩余可核销 ${money(selected.value.outstanding)} 元`
    return
  }
  try {
    const saved = await props.submitHandler({ allocations: [{ invoiceId: selected.value.id, amount: value }] })
    emit('saved', saved)
  } catch (e) {
    localError.value = e.message || '核销失败'
  }
}
</script>

<template>
  <div class="fin-mask" @click.self="emit('close')">
    <div class="fin-modal" role="dialog" aria-modal="true" aria-label="付款核销">
      <div class="fin-modal-head">
        <div>
          <h3>付款核销</h3>
          <p class="fin-muted fin-modal-sub">
            {{ payment.no }} · 付款 {{ money(payment.amount) }} · 待核销 {{ money(payment.remaining) }}
          </p>
        </div>
        <button class="fin-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>
      <div class="fin-modal-body">
        <StatusState v-if="!candidates.length" state="empty" title="暂无可核销发票" description="该供应商当前没有未结清的采购发票。" />
        <template v-else>
          <div class="fin-form-grid">
            <label class="fin-field fin-field-wide">
              <span>核销发票</span>
              <select v-model="invoiceId" aria-label="选择核销发票" @change="onInvoiceChange">
                <option v-for="item in candidates" :key="item.id" :value="item.id">
                  {{ item.no }} · {{ item.supplierName }} · 未付 {{ money(item.outstanding) }}
                </option>
              </select>
            </label>
            <label class="fin-field">
              <span>核销金额（元）</span>
              <input v-model.number="amount" type="number" min="0" step="100" />
            </label>
          </div>
        </template>
        <p v-if="localError || error" class="fin-form-error">{{ localError || error }}</p>
      </div>
      <div class="fin-modal-foot">
        <button class="fin-btn" type="button" @click="emit('close')">取消</button>
        <button class="fin-btn primary" type="button" :disabled="saving || !candidates.length" @click="submit">
          {{ saving ? '核销中…' : '确认核销' }}
        </button>
      </div>
    </div>
  </div>
</template>
