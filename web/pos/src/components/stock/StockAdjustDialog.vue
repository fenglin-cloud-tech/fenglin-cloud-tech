<script setup>
import { computed, reactive } from 'vue'
import ModalShell from '../ModalShell.vue'
import { currency, quantity as formatQuantity } from '../../format'

const props = defineProps({
  stock: { type: Object, default: null },
  storeName: { type: String, default: '' },
  catalog: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  skuCode: props.stock?.skuCode || '',
  skuName: props.stock?.skuName || '',
  onHandQuantity: Number(props.stock?.onHandQuantity || 0),
  unitCost: Number(props.stock?.unitCost || 0)
})

const errors = reactive({ text: '' })

const reserved = computed(() => Number(props.stock?.reservedQuantity || 0))

function applySku() {
  const item = props.catalog.find(entry => entry.skuCode === form.skuCode)
  if (item) {
    form.skuName = item.skuName
    if (!props.stock) {
      form.unitCost = Number(item.unitCost ?? 0)
    }
  }
}

function submit() {
  errors.text = ''
  if (!form.skuCode.trim()) {
    errors.text = '请选择或填写 SKU 编码'
    return
  }
  if (Number(form.onHandQuantity) < reserved.value) {
    errors.text = `在手数量不得低于已预留数量 ${reserved.value}`
    return
  }
  emit('submit', {
    skuCode: form.skuCode.trim(),
    skuName: form.skuName.trim(),
    onHandQuantity: Number(form.onHandQuantity) || 0,
    unitCost: Number(form.unitCost) || 0
  })
}
</script>

<template>
  <ModalShell
    title="初始化 / 调整门店库存"
    :subtitle="`${storeName} · 可用量 = 在手量 − 预留量`"
    @close="emit('close')"
  >
    <div class="pos-form-grid">
      <label class="pos-field span-2">
        <span class="pos-field-label">SKU *</span>
        <select v-if="!stock" v-model="form.skuCode" class="pos-select" @change="applySku">
          <option value="">请选择 SKU</option>
          <option v-for="item in catalog" :key="item.skuCode" :value="item.skuCode">
            {{ item.skuName }} · {{ item.skuCode }}
          </option>
        </select>
        <input v-else v-model="form.skuCode" class="pos-input" type="text" disabled />
      </label>
      <label class="pos-field span-2">
        <span class="pos-field-label">商品名称</span>
        <input v-model="form.skuName" class="pos-input" type="text" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">在手数量</span>
        <input v-model.number="form.onHandQuantity" class="pos-input" type="number" min="0" step="1" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">单位成本（元）</span>
        <input v-model.number="form.unitCost" class="pos-input" type="number" min="0" step="0.01" />
      </label>
    </div>

    <div v-if="stock" class="pos-facts" style="margin-top: 14px;">
      <div class="pos-fact"><span>已预留</span><b>{{ formatQuantity(stock.reservedQuantity) }}</b></div>
      <div class="pos-fact"><span>当前可用</span><b>{{ formatQuantity(stock.availableQuantity) }}</b></div>
      <div class="pos-fact"><span>累计销量</span><b>{{ formatQuantity(stock.soldQuantity) }}</b></div>
      <div class="pos-fact"><span>成本金额</span><b>{{ currency(stock.unitCost) }}</b></div>
    </div>
    <p class="pos-hint">在手数量低于已预留数量将被拒绝（409），避免全渠道锁库后超卖。</p>
    <p v-if="errors.text" class="pos-error">{{ errors.text }}</p>
    <p v-if="error" class="pos-error">{{ error }}</p>

    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">库存调整实时影响收银可用量</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '保存中…' : '保存库存' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
