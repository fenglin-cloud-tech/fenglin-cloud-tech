<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusState from '../components/StatusState.vue'
import { AR_RECEIPT_METHODS } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, default: null },
  customers: { type: Array, default: () => [] },
  invoices: { type: Array, default: () => [] },
  preselectCustomerId: { type: String, default: '' },
  preselectInvoiceId: { type: String, default: '' },
  preselectAmount: { type: Number, default: 0 },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'saved'])

function today() {
  return new Date().toISOString().slice(0, 10)
}

const form = reactive({
  customerId: props.preselectCustomerId || props.customers[0]?.id || '',
  date: today(),
  amount: props.preselectAmount || 0,
  method: 'BANK',
  bankAccount: '',
  memo: ''
})

const openInvoices = ref([...props.invoices])
const allocate = ref(Boolean(props.preselectInvoiceId))
const allocationInvoiceId = ref(props.preselectInvoiceId || '')
const allocationAmount = ref(props.preselectAmount || 0)
const localError = ref('')

const availableInvoices = computed(() => openInvoices.value.filter(item =>
  item.customerId === form.customerId
  && item.status !== 'DRAFT'
  && item.status !== 'VOID'
  && Number(item.outstanding) > 0))

const selectedInvoice = computed(() =>
  availableInvoices.value.find(item => item.id === allocationInvoiceId.value) || null)

async function loadInvoices() {
  if (!props.client || !form.customerId) {
    return
  }
  try {
    const data = await props.client.arInvoices({ customerId: form.customerId, status: 'ALL', size: 100 })
    openInvoices.value = data?.items || []
  } catch {
    // 发票加载失败时保留已传入的候选发票
  }
}

watch(() => form.customerId, () => {
  if (props.invoices.length && props.customers.length <= 1) {
    return
  }
  allocationInvoiceId.value = ''
  allocationAmount.value = 0
  allocate.value = false
  loadInvoices()
})

watch(() => form.amount, value => {
  if (allocate.value && !Number(allocationAmount.value)) {
    allocationAmount.value = Number(value) || 0
  }
})

function toggleAllocate() {
  if (allocate.value && !allocationInvoiceId.value && availableInvoices.value.length) {
    allocationInvoiceId.value = availableInvoices.value[0].id
    allocationAmount.value = Math.min(Number(form.amount) || 0, availableInvoices.value[0].outstanding)
  }
}

watch(allocationInvoiceId, id => {
  const invoice = availableInvoices.value.find(item => item.id === id)
  if (invoice) {
    allocationAmount.value = Math.min(Number(form.amount) || invoice.outstanding, invoice.outstanding)
  }
})

async function submit() {
  localError.value = ''
  if (!form.customerId) {
    localError.value = '请选择客户'
    return
  }
  if (Number(form.amount) <= 0) {
    localError.value = '收款金额必须大于零'
    return
  }
  const allocations = []
  if (allocate.value) {
    const invoice = selectedInvoice.value
    if (!invoice) {
      localError.value = '请选择需要核销的销售发票'
      return
    }
    const amount = Number(allocationAmount.value)
    if (amount <= 0) {
      localError.value = '核销金额必须大于零'
      return
    }
    if (amount > Number(form.amount)) {
      localError.value = '核销金额不能超过收款金额'
      return
    }
    if (amount > invoice.outstanding) {
      localError.value = `发票 ${invoice.no} 剩余可核销 ${money(invoice.outstanding)} 元`
      return
    }
    allocations.push({ invoiceId: invoice.id, amount })
  }
  try {
    const saved = await props.submitHandler({
      customerId: form.customerId,
      date: form.date,
      amount: Number(form.amount),
      method: form.method,
      bankAccount: form.bankAccount.trim(),
      memo: form.memo.trim(),
      allocations
    })
    emit('saved', saved)
  } catch (e) {
    localError.value = e.message || '收款单保存失败'
  }
}

onMounted(() => {
  if (!props.invoices.length) {
    loadInvoices()
  }
})
</script>

<template>
  <div class="fin-mask" @click.self="emit('close')">
    <div class="fin-modal" role="dialog" aria-modal="true" aria-label="登记收款单">
      <div class="fin-modal-head">
        <div>
          <h3>登记收款单</h3>
          <p class="fin-muted fin-modal-sub">收款单可同时核销销售发票；核销后发票未收金额实时更新。</p>
        </div>
        <button class="fin-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>
      <div class="fin-modal-body">
        <div class="fin-form-grid">
          <label class="fin-field">
            <span>客户</span>
            <select v-model="form.customerId" aria-label="选择收款客户">
              <option v-for="item in customers" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="fin-field">
            <span>收款日期</span>
            <input v-model="form.date" type="date" />
          </label>
          <label class="fin-field">
            <span>收款金额（元）</span>
            <input v-model.number="form.amount" type="number" min="0" step="100" />
          </label>
          <label class="fin-field">
            <span>收款方式</span>
            <select v-model="form.method">
              <option v-for="item in AR_RECEIPT_METHODS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="fin-field">
            <span>收款账户</span>
            <input v-model="form.bankAccount" type="text" placeholder="如 招商银行 6225 **** 8890" />
          </label>
          <label class="fin-field">
            <span>备注</span>
            <input v-model="form.memo" type="text" placeholder="收款说明" />
          </label>
        </div>

        <div class="fin-allocate-block">
          <label class="fin-checkbox">
            <input v-model="allocate" type="checkbox" @change="toggleAllocate" />
            <span>同时核销销售发票</span>
          </label>
          <template v-if="allocate">
            <StatusState v-if="!availableInvoices.length" state="empty" title="该客户暂无可核销发票" description="可先保存收款单，后续在收款列表执行核销。" />
            <template v-else>
              <div class="fin-form-grid">
                <label class="fin-field">
                  <span>核销发票</span>
                  <select v-model="allocationInvoiceId" aria-label="选择核销发票">
                    <option v-for="item in availableInvoices" :key="item.id" :value="item.id">
                      {{ item.no }} · 未收 {{ money(item.outstanding) }}
                    </option>
                  </select>
                </label>
                <label class="fin-field">
                  <span>核销金额（元）</span>
                  <input v-model.number="allocationAmount" type="number" min="0" step="100" />
                </label>
              </div>
              <p v-if="selectedInvoice" class="fin-muted" style="font-size: 12px; margin-top: 6px;">
                发票 {{ selectedInvoice.no }} 含税 {{ money(selectedInvoice.amount) }}，未收 {{ money(selectedInvoice.outstanding) }}。
              </p>
            </template>
          </template>
        </div>

        <p v-if="localError || error" class="fin-form-error">{{ localError || error }}</p>
      </div>
      <div class="fin-modal-foot">
        <button class="fin-btn" type="button" @click="emit('close')">取消</button>
        <button class="fin-btn primary" type="button" :disabled="saving" @click="submit">
          {{ saving ? '保存中…' : '保存收款单' }}
        </button>
      </div>
    </div>
  </div>
</template>
