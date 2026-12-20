<script setup>
import { computed, reactive } from 'vue'
import { currency } from '../../format'

const props = defineProps({
  request: { type: Object, default: null },
  parts: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  partId: '',
  quantity: 1,
  warehouse: '',
  note: ''
})

const selected = computed(() => props.parts.find(item => item.id === form.partId) || null)
const stockEnough = computed(() => !selected.value || Number(form.quantity) <= Number(selected.value.stock || 0))

function submit() {
  if (!form.partId || !stockEnough.value) {
    return
  }
  emit('submit', {
    partId: form.partId,
    quantity: Number(form.quantity || 1),
    warehouse: form.warehouse || selected.value?.warehouse || '',
    note: form.note
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(620px, 96vw);" role="dialog" aria-modal="true" aria-label="备件领用">
      <header class="crm-drawer-head">
        <div>
          <h2>备件领用</h2>
          <p class="crm-drawer-sub">{{ request?.no }} · {{ request?.accountName }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">备件 *</span>
            <select v-model="form.partId" class="crm-select" aria-label="备件">
              <option value="">请选择备件</option>
              <option v-for="item in parts" :key="item.id" :value="item.id">
                {{ item.no }} · {{ item.name }}（{{ item.model }}）· 库存 {{ item.stock }} {{ item.unit }}
              </option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">领用数量 *</span>
            <input v-model.number="form.quantity" class="crm-input" type="number" min="1" aria-label="领用数量" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">出库仓库</span>
            <input v-model="form.warehouse" class="crm-input" :placeholder="selected?.warehouse || '默认备件仓'" aria-label="出库仓库" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">领用说明</span>
            <input v-model="form.note" class="crm-input" aria-label="领用说明" placeholder="如：更换故障网关" />
          </label>
        </div>
        <div v-if="selected" class="crm-mini-list" style="margin-top: 12px;">
          <div class="crm-mini-row"><span>可用库存</span><span>{{ selected.stock }} {{ selected.unit }}（安全库存 {{ selected.safetyStock }}）</span></div>
          <div class="crm-mini-row"><span>单价 / 本次金额</span><span>{{ currency(selected.unitPrice) }} / {{ currency(Number(selected.unitPrice) * Number(form.quantity || 0)) }}</span></div>
        </div>
        <p v-if="!stockEnough" class="crm-error">领用数量超过可用库存。</p>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">备件领用后实时扣减库存，领用记录同时写入工单服务记录与备件台账。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn copper" type="button" :disabled="submitting || !form.partId || !stockEnough" @click="submit">
          {{ submitting ? '提交中…' : '确认领用' }}
        </button>
      </footer>
    </div>
  </div>
</template>
