<script setup>
import { reactive } from 'vue'
import ModalShell from '../ModalShell.vue'
import { PROMO_TYPES } from '../../constants'

const props = defineProps({
  stores: { type: Array, default: () => [] },
  storeId: { type: String, default: '' },
  catalog: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

function localInput(offsetDays = 0) {
  const date = new Date()
  date.setDate(date.getDate() + offsetDays)
  const pad = value => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

const form = reactive({
  name: '',
  type: 'FULL_REDUCTION',
  priority: 10,
  stackable: false,
  storeId: props.storeId || '',
  startAt: localInput(0),
  endAt: localInput(30),
  minAmount: 100,
  discountRatePercent: 0,
  reduceAmount: 15,
  description: '',
  rules: []
})

const errors = reactive({ text: '' })

function addRule() {
  form.rules.push({
    skuCode: '',
    minQuantity: 0,
    minAmount: 0,
    discountRatePercent: 0,
    reduceAmount: 0
  })
}

function removeRule(index) {
  form.rules.splice(index, 1)
}

function submit() {
  errors.text = ''
  if (!form.name.trim()) {
    errors.text = '请填写活动名称'
    return
  }
  const hasRuleDiscount = form.rules.some(rule =>
    Number(rule.discountRatePercent) > 0 || Number(rule.reduceAmount) > 0)
  if (!(Number(form.discountRatePercent) > 0) && !(Number(form.reduceAmount) > 0) && !hasRuleDiscount) {
    errors.text = '请至少配置整单优惠或一条 SKU 规则优惠'
    return
  }
  emit('submit', {
    name: form.name.trim(),
    type: form.type,
    priority: Number(form.priority) || 0,
    stackable: Boolean(form.stackable),
    storeId: form.storeId || undefined,
    startAt: form.startAt,
    endAt: form.endAt,
    minAmount: Number(form.minAmount) || 0,
    discountRate: Number(form.discountRatePercent) > 0 ? Number(form.discountRatePercent) / 100 : undefined,
    reduceAmount: Number(form.reduceAmount) > 0 ? Number(form.reduceAmount) : undefined,
    description: form.description.trim(),
    rules: form.rules.map(rule => ({
      skuCode: rule.skuCode || undefined,
      minQuantity: Number(rule.minQuantity) || 0,
      minAmount: Number(rule.minAmount) || 0,
      discountRate: Number(rule.discountRatePercent) > 0 ? Number(rule.discountRatePercent) / 100 : undefined,
      reduceAmount: Number(rule.reduceAmount) > 0 ? Number(rule.reduceAmount) : undefined
    }))
  })
}
</script>

<template>
  <ModalShell
    title="新建促销活动"
    subtitle="保存为草稿；发布时校验同门店同优先级时间重叠冲突"
    width="760px"
    @close="emit('close')"
  >
    <div class="pos-form-grid">
      <label class="pos-field span-2">
        <span class="pos-field-label">活动名称 *</span>
        <input v-model="form.name" class="pos-input" type="text" placeholder="如：周末满 200 减 30" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">活动类型</span>
        <select v-model="form.type" class="pos-select">
          <option v-for="item in PROMO_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </label>
      <label class="pos-field">
        <span class="pos-field-label">适用门店</span>
        <select v-model="form.storeId" class="pos-select">
          <option value="">全部门店</option>
          <option v-for="store in stores" :key="store.id" :value="store.id">{{ store.name }}</option>
        </select>
      </label>
      <label class="pos-field">
        <span class="pos-field-label">优先级（降序执行）</span>
        <input v-model.number="form.priority" class="pos-input" type="number" step="1" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">叠加规则</span>
        <label class="pos-check" style="margin-top: 8px;">
          <input v-model="form.stackable" type="checkbox" />
          可与其他活动叠加
        </label>
      </label>
      <label class="pos-field">
        <span class="pos-field-label">开始时间</span>
        <input v-model="form.startAt" class="pos-input" type="datetime-local" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">结束时间</span>
        <input v-model="form.endAt" class="pos-input" type="datetime-local" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">整单门槛金额（元）</span>
        <input v-model.number="form.minAmount" class="pos-input" type="number" min="0" step="0.01" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">整单折扣率（%，10 = 减免 10%）</span>
        <input v-model.number="form.discountRatePercent" class="pos-input" type="number" min="0" max="100" step="0.1" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">整单立减金额（元）</span>
        <input v-model.number="form.reduceAmount" class="pos-input" type="number" min="0" step="0.01" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">活动说明</span>
        <input v-model="form.description" class="pos-input" type="text" placeholder="展示在活动列表" />
      </label>
    </div>

    <div class="pos-rule-editor">
      <div class="pos-rule-editor-head">
        <strong>SKU 级规则</strong>
        <span class="pos-muted">规则优先于整单优惠；SKU 留空表示全店商品</span>
        <button class="pos-btn small" type="button" @click="addRule">添加规则</button>
      </div>
      <div v-if="!form.rules.length" class="pos-hint">未配置 SKU 规则时，按整单门槛与整单优惠执行。</div>
      <div v-for="(rule, index) in form.rules" :key="index" class="pos-rule-row">
        <select v-model="rule.skuCode" class="pos-select">
          <option value="">全店商品</option>
          <option v-for="item in catalog" :key="item.skuCode" :value="item.skuCode">
            {{ item.skuName }} · {{ item.skuCode }}
          </option>
        </select>
        <input v-model.number="rule.minQuantity" class="pos-input" type="number" min="0" placeholder="满件数" aria-label="规则满件数" />
        <input v-model.number="rule.minAmount" class="pos-input" type="number" min="0" placeholder="满金额" aria-label="规则满金额" />
        <input v-model.number="rule.discountRatePercent" class="pos-input" type="number" min="0" placeholder="折扣率 %" aria-label="规则折扣率" />
        <input v-model.number="rule.reduceAmount" class="pos-input" type="number" min="0" placeholder="立减金额" aria-label="规则立减金额" />
        <button class="pos-link-btn" type="button" @click="removeRule(index)">删除</button>
      </div>
    </div>

    <p class="pos-hint">
      执行口径：按 priority 降序，非叠加活动命中后跳过后续非叠加活动；优惠按行金额比例分摊，尾差由末行吸收。
    </p>
    <p v-if="errors.text" class="pos-error">{{ errors.text }}</p>
    <p v-if="error" class="pos-error">{{ error }}</p>

    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">创建后状态为草稿，需发布才会参与试算</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '保存中…' : '保存草稿' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
