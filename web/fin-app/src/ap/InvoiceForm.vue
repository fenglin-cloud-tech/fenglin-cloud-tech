<script setup>
import { computed, reactive, ref } from 'vue'
import { money } from '../format'

const props = defineProps({
  suppliers: { type: Array, default: () => [] },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'saved'])

function today() {
  return new Date().toISOString().slice(0, 10)
}

function addDays(date, days) {
  const next = new Date(`${date}T00:00:00`)
  next.setDate(next.getDate() + days)
  return next.toISOString().slice(0, 10)
}

const form = reactive({
  supplierId: props.suppliers[0]?.id || '',
  invoiceNo: '',
  issueDate: today(),
  dueDate: addDays(today(), 30),
  amount: 100000,
  taxRate: 13,
  memo: ''
})

const localError = ref('')

const selected = computed(() => props.suppliers.find(item => item.id === form.supplierId) || null)
const netAmount = computed(() => Math.round((Number(form.amount) / 1.13) * 100) / 100)

function onSupplierChange() {
  if (selected.value) {
    form.dueDate = addDays(form.issueDate, Number(selected.value.paymentTerms) || 30)
  }
}

async function submit() {
  localError.value = ''
  if (!form.supplierId) {
    localError.value = '请选择供应商'
    return
  }
  if (!form.invoiceNo.trim()) {
    localError.value = '请填写供应商发票号'
    return
  }
  if (Number(form.amount) <= 0) {
    localError.value = '发票金额必须大于零'
    return
  }
  if (form.dueDate < form.issueDate) {
    localError.value = '到期日不能早于开票日'
    return
  }
  try {
    const saved = await props.submitHandler({
      supplierId: form.supplierId,
      invoiceNo: form.invoiceNo.trim(),
      issueDate: form.issueDate,
      dueDate: form.dueDate,
      amount: Number(form.amount),
      taxRate: Number(form.taxRate) || 13,
      memo: form.memo.trim()
    })
    emit('saved', saved)
  } catch (e) {
    localError.value = e.message || '采购发票保存失败'
  }
}
</script>

<template>
  <div class="fin-mask" @click.self="emit('close')">
    <div class="fin-modal fin-modal-wide" role="dialog" aria-modal="true" aria-label="新建采购发票">
      <div class="fin-modal-head">
        <div>
          <h3>新建采购发票</h3>
          <p class="fin-muted fin-modal-sub">保存为草稿后，具备 <code>fin:ap:register</code> 权限的会计可登记入账。</p>
        </div>
        <button class="fin-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>
      <div class="fin-modal-body">
        <div class="fin-form-grid">
          <label class="fin-field">
            <span>供应商</span>
            <select v-model="form.supplierId" aria-label="选择供应商" @change="onSupplierChange">
              <option v-for="item in suppliers" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="fin-field">
            <span>供应商发票号</span>
            <input v-model="form.invoiceNo" type="text" placeholder="增值税发票号码" />
          </label>
          <label class="fin-field">
            <span>开票日期</span>
            <input v-model="form.issueDate" type="date" />
          </label>
          <label class="fin-field">
            <span>到期日</span>
            <input v-model="form.dueDate" type="date" />
          </label>
          <label class="fin-field">
            <span>含税金额（元）</span>
            <input v-model.number="form.amount" type="number" min="0" step="100" />
          </label>
          <label class="fin-field">
            <span>税率（%）</span>
            <select v-model.number="form.taxRate">
              <option :value="13">13%</option>
              <option :value="9">9%</option>
              <option :value="6">6%</option>
              <option :value="0">0%</option>
            </select>
          </label>
          <label class="fin-field">
            <span>不含税金额（自动计算）</span>
            <input :value="money(netAmount)" type="text" readonly />
          </label>
          <label class="fin-field fin-field-wide">
            <span>发票摘要</span>
            <input v-model="form.memo" type="text" placeholder="如 冷轧钢板采购（12 月批次）" />
          </label>
        </div>

        <div v-if="selected" class="fin-credit-card" :class="{ 'is-warn': selected.status === 'FROZEN' }">
          <div class="fin-credit-head">
            <span class="fin-strong">供应商往来提示</span>
            <span class="fin-num">应付 {{ money(selected.payableBalance) }} · 预付 {{ money(selected.prepaidBalance) }}</span>
          </div>
          <p class="fin-muted">
            <template v-if="selected.status === 'FROZEN'">该供应商已冻结，采购发票可保存草稿，但不可登记付款与核销。</template>
            <template v-else>账期 {{ selected.paymentTerms }} 天，保存后请在「采购发票」中登记入账。</template>
          </p>
        </div>

        <p v-if="localError || error" class="fin-form-error">{{ localError || error }}</p>
      </div>
      <div class="fin-modal-foot">
        <button class="fin-btn" type="button" @click="emit('close')">取消</button>
        <button class="fin-btn primary" type="button" :disabled="saving" @click="submit">
          {{ saving ? '保存中…' : '保存为草稿' }}
        </button>
      </div>
    </div>
  </div>
</template>
