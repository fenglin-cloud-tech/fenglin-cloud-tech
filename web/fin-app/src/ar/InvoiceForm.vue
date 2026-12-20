<script setup>
import { computed, reactive, ref } from 'vue'
import { money } from '../format'
import { creditState } from './constants'

const props = defineProps({
  customers: { type: Array, default: () => [] },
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
  customerId: props.customers[0]?.id || '',
  issueDate: today(),
  dueDate: addDays(today(), 30),
  amount: 100000,
  taxRate: 13,
  memo: ''
})

const localError = ref('')

const selected = computed(() => props.customers.find(item => item.id === form.customerId) || null)
const credit = computed(() => (selected.value ? creditState(selected.value) : null))
const projected = computed(() => (selected.value ? Number(selected.value.usedCredit) + Number(form.amount || 0) : 0))
const projectedRatio = computed(() => {
  const limit = Number(selected.value?.creditLimit) || 0
  return limit > 0 ? Math.round((projected.value / limit) * 1000) / 10 : 0
})
const overLimit = computed(() => projectedRatio.value > 100)
const netAmount = computed(() => Math.round((Number(form.amount) / 1.13) * 100) / 100)

function onCustomerChange() {
  const customer = selected.value
  if (customer) {
    form.dueDate = addDays(form.issueDate, Number(customer.paymentTerms) || 30)
  }
}

async function submit() {
  localError.value = ''
  if (!form.customerId) {
    localError.value = '请选择客户'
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
      customerId: form.customerId,
      issueDate: form.issueDate,
      dueDate: form.dueDate,
      amount: Number(form.amount),
      taxRate: Number(form.taxRate) || 13,
      memo: form.memo.trim()
    })
    emit('saved', saved)
  } catch (e) {
    localError.value = e.message || '销售发票保存失败'
  }
}
</script>

<template>
  <div class="fin-mask" @click.self="emit('close')">
    <div class="fin-modal fin-modal-wide" role="dialog" aria-modal="true" aria-label="新建销售发票">
      <div class="fin-modal-head">
        <div>
          <h3>新建销售发票</h3>
          <p class="fin-muted fin-modal-sub">保存为草稿后，具备 <code>fin:ar:issue</code> 权限的会计可确认开票并确认收入。</p>
        </div>
        <button class="fin-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>
      <div class="fin-modal-body">
        <div class="fin-form-grid">
          <label class="fin-field">
            <span>客户</span>
            <select v-model="form.customerId" aria-label="选择客户" @change="onCustomerChange">
              <option v-for="item in customers" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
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
            <input v-model="form.memo" type="text" placeholder="如 企业协同平台年度订阅" />
          </label>
        </div>

        <div v-if="selected" class="fin-credit-card" :class="{ 'is-danger': overLimit, 'is-warn': credit?.key === 'warning' && !overLimit }">
          <div class="fin-credit-head">
            <span class="fin-strong">客户信用额度提示</span>
            <span class="fin-num">{{ money(selected.usedCredit) }} / {{ money(selected.creditLimit) }}</span>
          </div>
          <div class="fin-bar-track">
            <span class="fin-bar-fill" :class="`tone-${overLimit ? 'danger' : credit?.key === 'warning' ? 'warn' : 'ok'}`" :style="{ width: `${Math.min(100, projectedRatio)}%` }"></span>
          </div>
          <p class="fin-muted">
            本单开票后预计占用 {{ projectedRatio }}%
            <template v-if="overLimit">，已超过信用额度，请先完成信用审批或收取预收款。</template>
            <template v-else-if="credit?.key === 'warning'">，已接近信用额度，建议关注回款进度。</template>
            <template v-else>，额度占用正常。</template>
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
