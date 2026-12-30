<script setup>
import { computed, reactive } from 'vue'
import ModalShell from '../ModalShell.vue'
import { currency, quantity as formatQuantity, round2, today } from '../../format'

const props = defineProps({
  storeName: { type: String, default: '' },
  stocks: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  businessDate: today(),
  remark: '',
  applyAdjustment: false,
  lines: []
})

const errors = reactive({ text: '' })

props.stocks.slice(0, 3).forEach(stock => {
  form.lines.push({
    skuCode: stock.skuCode,
    skuName: stock.skuName,
    systemQuantity: Number(stock.onHandQuantity || 0),
    unitCost: Number(stock.unitCost || 0),
    channelQuantity: Number(stock.onHandQuantity || 0),
    reason: ''
  })
})

function addLine() {
  const item = props.stocks.find(stock => !form.lines.some(line => line.skuCode === stock.skuCode))
  if (!item) {
    return
  }
  form.lines.push({
    skuCode: item.skuCode,
    skuName: item.skuName,
    systemQuantity: Number(item.onHandQuantity || 0),
    unitCost: Number(item.unitCost || 0),
    channelQuantity: Number(item.onHandQuantity || 0),
    reason: ''
  })
}

function removeLine(index) {
  form.lines.splice(index, 1)
}

function diffOf(line) {
  return round2((Number(line.channelQuantity) || 0) - (Number(line.systemQuantity) || 0))
}

function diffAmountOf(line) {
  return round2(diffOf(line) * (Number(line.unitCost) || 0))
}

const totals = computed(() => ({
  system: round2(form.lines.reduce((sum, line) => sum + (Number(line.systemQuantity) || 0), 0)),
  channel: round2(form.lines.reduce((sum, line) => sum + (Number(line.channelQuantity) || 0), 0)),
  diff: round2(form.lines.reduce((sum, line) => sum + diffOf(line), 0)),
  amount: round2(form.lines.reduce((sum, line) => sum + diffAmountOf(line), 0))
}))

function submit() {
  errors.text = ''
  if (!form.lines.length) {
    errors.text = '请至少选择一行 SKU'
    return
  }
  if (form.lines.some(line => Number(line.channelQuantity) < 0)) {
    errors.text = '渠道数量不能为负数'
    return
  }
  emit('submit', {
    businessDate: form.businessDate,
    remark: form.remark.trim(),
    applyAdjustment: form.applyAdjustment,
    lines: form.lines.map(line => ({
      skuCode: line.skuCode,
      skuName: line.skuName,
      channelQuantity: Number(line.channelQuantity) || 0,
      unitCost: Number(line.unitCost) || 0,
      reason: line.reason.trim()
    }))
  })
}
</script>

<template>
  <ModalShell
    title="创建渠道库存对账"
    :subtitle="`${storeName} · 系统数量取门店在手库存，渠道数量由盘点录入`"
    width="860px"
    @close="emit('close')"
  >
    <div class="pos-form-grid">
      <label class="pos-field">
        <span class="pos-field-label">营业日</span>
        <input v-model="form.businessDate" class="pos-input" type="date" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">备注</span>
        <input v-model="form.remark" class="pos-input" type="text" placeholder="对账说明" />
      </label>
      <label class="pos-field span-2">
        <span class="pos-check">
          <input v-model="form.applyAdjustment" type="checkbox" />
          创建即确认并回写在手库存（渠道数量低于预留将返回 409）
        </span>
      </label>
    </div>

    <div class="pos-pricing-lines">
      <div class="pos-pricing-head">
        <strong>对账 SKU</strong>
        <div class="pos-actions">
          <span class="pos-muted">差异 {{ formatQuantity(totals.diff) }} 件 / {{ currency(totals.amount) }}</span>
          <button class="pos-btn small" type="button" @click="addLine">添加 SKU</button>
        </div>
      </div>
      <table v-if="form.lines.length" class="pos-table" style="min-width: 760px;">
        <thead>
          <tr>
            <th>SKU / 商品</th>
            <th class="is-right">系统数量</th>
            <th class="is-right">渠道数量</th>
            <th class="is-right">差异</th>
            <th class="is-right">差异金额</th>
            <th>差异原因</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(line, index) in form.lines" :key="line.skuCode">
            <td>
              <span class="pos-cell-main">{{ line.skuName }}</span>
              <span class="pos-cell-sub">{{ line.skuCode }}</span>
            </td>
            <td class="is-right pos-num">{{ formatQuantity(line.systemQuantity) }}</td>
            <td class="is-right">
              <input
                v-model.number="line.channelQuantity"
                class="pos-input pos-qty-input"
                type="number"
                min="0"
                step="1"
                :aria-label="`${line.skuName} 渠道数量`"
              />
            </td>
            <td class="is-right pos-num" :class="diffOf(line) === 0 ? 'pos-ok-text' : 'pos-danger-text'">
              {{ formatQuantity(diffOf(line)) }}
            </td>
            <td class="is-right pos-num">{{ currency(diffAmountOf(line)) }}</td>
            <td>
              <input v-model="line.reason" class="pos-input" type="text" placeholder="如：盘点少 2 件" />
            </td>
            <td class="is-right">
              <button class="pos-link-btn" type="button" @click="removeLine(index)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-else class="pos-hint">当前门店暂无可对账 SKU，请先在「门店库存」初始化库存。</div>
    </div>

    <p class="pos-hint">
      系统数量合计 {{ formatQuantity(totals.system) }}，渠道数量合计 {{ formatQuantity(totals.channel) }}；
      确认后将按渠道数量回写门店在手库存。
    </p>
    <p v-if="errors.text" class="pos-error">{{ errors.text }}</p>
    <p v-if="error" class="pos-error">{{ error }}</p>

    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">创建后为待确认状态，确认时再次校验预留数量</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '创建中…' : '创建对账单' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
