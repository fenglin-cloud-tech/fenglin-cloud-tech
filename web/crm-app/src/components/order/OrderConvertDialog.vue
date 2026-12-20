<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import { addDays, currency, dateText, today } from '../../format'

const props = defineProps({
  quotes: { type: Array, default: () => [] },
  contracts: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const availableQuotes = computed(() => props.quotes.filter(item => ['APPROVED', 'CONVERTED'].includes(item.status)))
const availableContracts = computed(() => props.contracts.filter(item => ['SIGNED', 'ACTIVE', 'CLOSED'].includes(item.status)))

const form = reactive({
  source: availableQuotes.value.length ? 'QUOTE' : 'CONTRACT',
  quoteId: availableQuotes.value[0]?.id || '',
  contractId: availableContracts.value[0]?.id || '',
  expectedDeliveryDate: addDays(today(), 14),
  remark: ''
})

const selected = computed(() => {
  if (form.source === 'QUOTE') {
    return availableQuotes.value.find(item => item.id === form.quoteId) || null
  }
  return availableContracts.value.find(item => item.id === form.contractId) || null
})

const selectedAmount = computed(() => {
  if (!selected.value) {
    return 0
  }
  return form.source === 'QUOTE' ? selected.value.amount : selected.value.amount
})

const canSubmit = computed(() =>
  form.source === 'QUOTE' ? Boolean(form.quoteId) : Boolean(form.contractId))

function submit() {
  if (!canSubmit.value) {
    return
  }
  emit('submit', {
    source: form.source,
    quoteId: form.source === 'QUOTE' ? form.quoteId : '',
    contractId: form.source === 'CONTRACT' ? form.contractId : '',
    expectedDeliveryDate: form.expectedDeliveryDate,
    remark: form.remark
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(760px, 96vw);" role="dialog" aria-modal="true" aria-label="从报价或合同转入订单">
      <header class="crm-drawer-head">
        <div>
          <h2>从报价 / 合同转入订单</h2>
          <p class="crm-drawer-sub">选择已批准报价或已签署合同，自动带出客户、金额与行项目。</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-actions" style="justify-content: flex-start; margin-bottom: 14px;">
          <button
            class="crm-btn small"
            :class="{ primary: form.source === 'QUOTE' }"
            type="button"
            @click="form.source = 'QUOTE'"
          >
            从报价转入
          </button>
          <button
            class="crm-btn small"
            :class="{ primary: form.source === 'CONTRACT' }"
            type="button"
            @click="form.source = 'CONTRACT'"
          >
            从合同转入
          </button>
        </div>

        <label v-if="form.source === 'QUOTE'" class="crm-field">
          <span class="crm-field-label">已批准报价 *</span>
          <select v-model="form.quoteId" class="crm-select" aria-label="选择报价">
            <option value="">请选择报价单</option>
            <option v-for="item in availableQuotes" :key="item.id" :value="item.id">
              {{ item.no }} · {{ item.accountName }} · {{ currency(item.amount) }}
            </option>
          </select>
        </label>
        <label v-else class="crm-field">
          <span class="crm-field-label">已签署合同 *</span>
          <select v-model="form.contractId" class="crm-select" aria-label="选择合同">
            <option value="">请选择销售合同</option>
            <option v-for="item in availableContracts" :key="item.id" :value="item.id">
              {{ item.no }} · {{ item.accountName }} · {{ currency(item.amount) }}
            </option>
          </select>
        </label>

        <div v-if="selected" class="crm-card" style="margin-top: 14px; padding: 13px; box-shadow: none;">
          <div class="crm-360-head">
            <strong>{{ selected.no }}</strong>
            <StatusBadge :kind="form.source === 'QUOTE' ? 'quote' : 'contract'" :value="selected.status" />
          </div>
          <div class="crm-360-amount">{{ currency(selectedAmount) }}</div>
          <dl class="crm-facts" style="margin-top: 10px;">
            <div class="crm-fact"><dt>客户</dt><dd>{{ selected.accountName }}</dd></div>
            <div class="crm-fact"><dt>负责人</dt><dd>{{ selected.owner || '—' }}</dd></div>
            <div class="crm-fact">
              <dt>{{ form.source === 'QUOTE' ? '有效期至' : '合同到期' }}</dt>
              <dd>{{ dateText(form.source === 'QUOTE' ? selected.validUntil : selected.endDate) }}</dd>
            </div>
            <div class="crm-fact">
              <dt>{{ form.source === 'QUOTE' ? '关联商机' : '付款条件' }}</dt>
              <dd>{{ form.source === 'QUOTE' ? (selected.opportunityName || '—') : (selected.paymentTerms || '—') }}</dd>
            </div>
          </dl>
        </div>

        <div class="crm-form-grid" style="margin-top: 14px;">
          <label class="crm-field">
            <span class="crm-field-label">预计交付</span>
            <input v-model="form.expectedDeliveryDate" class="crm-input" type="date" aria-label="预计交付" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">备注</span>
            <input v-model="form.remark" class="crm-input" placeholder="转单说明将写入订单备注" aria-label="转单备注" />
          </label>
        </div>

        <p v-if="!availableQuotes.length && form.source === 'QUOTE'" class="crm-hint">
          暂无已批准报价，请先在「报价与销售合同」中完成报价审批。
        </p>
        <p v-if="!availableContracts.length && form.source === 'CONTRACT'" class="crm-hint">
          暂无已签署合同，请先完成合同签署。
        </p>
        <p v-if="error" class="crm-error">{{ error }}</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn copper" type="button" :disabled="submitting || !canSubmit" @click="submit">
          {{ submitting ? '转入中…' : '生成销售订单' }}
        </button>
      </footer>
    </div>
  </div>
</template>
