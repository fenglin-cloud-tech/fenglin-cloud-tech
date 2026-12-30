<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import { currency, dateText, today } from '../../format'

const props = defineProps({
  order: { type: Object, default: null },
  candidates: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  invoiceNo: '',
  invoiceDate: today(),
  amount: Number(props.order?.outstandingAmount || props.order?.amount || 0),
  remark: ''
})

function submit() {
  if (!form.invoiceNo.trim() || !Number(form.amount)) {
    return
  }
  emit('submit', {
    invoiceNo: form.invoiceNo.trim(),
    invoiceDate: form.invoiceDate,
    amount: Number(form.amount),
    status: 'ISSUED',
    remark: form.remark
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(720px, 96vw);" role="dialog" aria-modal="true" aria-label="关联销售发票">
      <header class="crm-drawer-head">
        <div>
          <h2>关联销售发票</h2>
          <p class="crm-drawer-sub">{{ order?.no }} · {{ order?.accountName }} · 契约只保存来源发票号与金额引用</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div v-if="candidates.length" class="crm-version-list" style="margin-bottom: 14px;">
          <div v-for="invoice in candidates" :key="invoice.id" class="crm-version">
            <div>
              <strong>{{ invoice.no }}</strong>
              <StatusBadge kind="invoice" :value="invoice.status" style="margin-left: 6px;" />
              <div class="crm-version-note">{{ dateText(invoice.issuedAt) }} 开票</div>
            </div>
            <div class="crm-num">{{ currency(invoice.amount) }}</div>
          </div>
        </div>

        <div class="crm-form-grid">
          <label class="crm-field">
            <span class="crm-field-label">发票号 *</span>
            <input v-model="form.invoiceNo" class="crm-input" placeholder="如 INV-2026-0001" aria-label="发票号" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">开票日期</span>
            <input v-model="form.invoiceDate" class="crm-input" type="date" aria-label="开票日期" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">发票金额（元）*</span>
            <input v-model.number="form.amount" class="crm-input" type="number" min="0" aria-label="发票金额" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">备注</span>
            <input v-model="form.remark" class="crm-input" aria-label="发票备注" />
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">发票号在租户内唯一；关联后订单已开票金额与开票状态按发票汇总。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.invoiceNo.trim() || !Number(form.amount)"
          @click="submit"
        >
          {{ submitting ? '保存中…' : '关联发票' }}
        </button>
      </footer>
    </div>
  </div>
</template>
