<script setup>
import { computed, reactive } from 'vue'
import { TAX_RATES } from '../../constants'
import { currency, percent, today } from '../../format'

const props = defineProps({
  accounts: { type: Array, default: () => [] },
  opportunities: { type: Array, default: () => [] },
  initial: { type: Object, default: null },
  mode: { type: String, default: 'create' },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

function blankLine() {
  return { itemName: '', spec: '', unit: '项', quantity: 1, unitPrice: 0, discountRate: 0 }
}

const form = reactive({
  accountId: props.initial?.accountId || props.accounts[0]?.id || '',
  opportunityId: props.initial?.opportunityId || '',
  validUntil: props.initial?.validUntil || today(),
  taxRate: props.initial?.taxRate ?? 0.06,
  remark: props.initial?.remark || '',
  note: '',
  lines: (props.initial?.lines || []).length
    ? props.initial.lines.map(line => ({
      itemName: line.itemName,
      spec: line.spec || '',
      unit: line.unit || '项',
      quantity: Number(line.quantity || 1),
      unitPrice: Number(line.unitPrice || 0),
      discountRate: Number(line.discountRate || 0)
    }))
    : [blankLine()]
})

const totals = computed(() => {
  const gross = form.lines.reduce((total, line) => total + Number(line.quantity || 0) * Number(line.unitPrice || 0), 0)
  const net = form.lines.reduce(
    (total, line) => total + Number(line.quantity || 0) * Number(line.unitPrice || 0) * (1 - Number(line.discountRate || 0)),
    0
  )
  const tax = net * Number(form.taxRate || 0)
  return {
    gross,
    net,
    tax,
    total: net + tax,
    discountRate: gross > 0 ? (gross - net) / gross : 0
  }
})

const accountOpportunities = computed(() =>
  props.opportunities.filter(item => !form.accountId || item.accountId === form.accountId))

function addLine() {
  form.lines.push(blankLine())
}

function removeLine(index) {
  if (form.lines.length <= 1) {
    return
  }
  form.lines.splice(index, 1)
}

function submit() {
  const lines = form.lines.filter(line => line.itemName.trim())
  if (!form.accountId || !lines.length) {
    return
  }
  emit('submit', {
    accountId: form.accountId,
    opportunityId: form.opportunityId,
    validUntil: form.validUntil,
    taxRate: Number(form.taxRate),
    remark: form.remark,
    note: form.note,
    lines: lines.map(line => ({
      itemName: line.itemName,
      spec: line.spec,
      unit: line.unit,
      quantity: Number(line.quantity || 0),
      unitPrice: Number(line.unitPrice || 0),
      discountRate: Number(line.discountRate || 0)
    }))
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(920px, 96vw);" role="dialog" aria-modal="true" aria-label="报价单表单">
      <header class="crm-drawer-head">
        <div>
          <h2>{{ mode === 'version' ? `新建报价版本 V${(initial?.version || 1) + 1}` : '新建报价单' }}</h2>
          <p class="crm-drawer-sub">
            行项目折扣与整体折扣共同决定未税金额；提交审批后进入审批流，批准后方可转合同。
          </p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid" style="grid-template-columns: repeat(4, minmax(0, 1fr));">
          <label v-if="mode !== 'version'" class="crm-field" style="grid-column: span 2;">
            <span class="crm-field-label">报价客户 *</span>
            <select v-model="form.accountId" class="crm-select" aria-label="报价客户">
              <option value="">请选择客户</option>
              <option v-for="item in accounts" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label v-else class="crm-field" style="grid-column: span 2;">
            <span class="crm-field-label">报价客户</span>
            <input class="crm-input" :value="initial?.accountName" disabled aria-label="报价客户" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">关联商机</span>
            <select v-model="form.opportunityId" class="crm-select" aria-label="关联商机">
              <option value="">不关联商机</option>
              <option v-for="item in accountOpportunities" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">有效期至</span>
            <input v-model="form.validUntil" class="crm-input" type="date" aria-label="有效期" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">税率</span>
            <select v-model.number="form.taxRate" class="crm-select" aria-label="税率">
              <option v-for="rate in TAX_RATES" :key="rate" :value="rate">{{ percent(rate, 0) }}</option>
            </select>
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">备注</span>
            <input v-model="form.remark" class="crm-input" aria-label="备注" />
          </label>
          <label v-if="mode === 'version'" class="crm-field span-2">
            <span class="crm-field-label">版本变更说明</span>
            <input v-model="form.note" class="crm-input" placeholder="如：按客户预算调整折扣" aria-label="版本说明" />
          </label>
        </div>

        <div class="crm-card" style="margin-top: 16px; padding: 12px; box-shadow: none;">
          <div class="crm-actions" style="justify-content: space-between; margin-bottom: 8px;">
            <strong style="font-size: 12px;">行项目与折扣</strong>
            <button class="crm-btn small" type="button" @click="addLine">+ 增加行</button>
          </div>
          <div style="overflow-x: auto;">
            <table class="crm-lines" style="min-width: 720px;">
              <thead>
                <tr>
                  <th style="min-width: 200px;">项目名称</th>
                  <th>规格</th>
                  <th style="width: 64px;">单位</th>
                  <th style="width: 74px;">数量</th>
                  <th style="width: 110px;">单价（元）</th>
                  <th style="width: 80px;">折扣</th>
                  <th style="width: 110px;" class="is-right">行金额</th>
                  <th style="width: 46px;"></th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(line, index) in form.lines" :key="index">
                  <td><input v-model="line.itemName" aria-label="项目名称" placeholder="如：平台订阅（企业版）" /></td>
                  <td><input v-model="line.spec" aria-label="规格" /></td>
                  <td><input v-model="line.unit" aria-label="单位" /></td>
                  <td><input v-model.number="line.quantity" type="number" min="0" aria-label="数量" /></td>
                  <td><input v-model.number="line.unitPrice" type="number" min="0" aria-label="单价" /></td>
                  <td><input v-model.number="line.discountRate" type="number" min="0" max="1" step="0.01" aria-label="行折扣" /></td>
                  <td class="is-right crm-num">
                    {{ currency(Number(line.quantity || 0) * Number(line.unitPrice || 0) * (1 - Number(line.discountRate || 0))) }}
                  </td>
                  <td class="is-right">
                    <button
                      class="crm-link-btn"
                      type="button"
                      aria-label="删除行"
                      :disabled="form.lines.length <= 1"
                      @click="removeLine(index)"
                    >
                      删除
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <div class="crm-totals">
            <div class="crm-totals-row"><span>未折扣合计</span><span class="crm-num">{{ currency(totals.gross) }}</span></div>
            <div class="crm-totals-row"><span>整体折扣</span><span class="crm-num">{{ percent(totals.discountRate, 1) }}</span></div>
            <div class="crm-totals-row"><span>未税金额</span><span class="crm-num">{{ currency(totals.net) }}</span></div>
            <div class="crm-totals-row"><span>税额（{{ percent(form.taxRate, 0) }}）</span><span class="crm-num">{{ currency(totals.tax) }}</span></div>
            <div class="crm-totals-row is-total"><span>含税总额</span><span class="crm-num">{{ currency(totals.total) }}</span></div>
          </div>
        </div>

        <p v-if="error" class="crm-error">{{ error }}</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.accountId || !form.lines.some(line => line.itemName.trim())"
          @click="submit"
        >
          {{ submitting ? '保存中…' : (mode === 'version' ? '保存新版本' : '创建报价单') }}
        </button>
      </footer>
    </div>
  </div>
</template>
