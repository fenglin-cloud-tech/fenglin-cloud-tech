<script setup>
import { computed, reactive } from 'vue'
import ModalShell from '../ModalShell.vue'

const props = defineProps({
  registers: { type: Array, default: () => [] },
  defaultRegisterId: { type: String, default: '' },
  storeName: { type: String, default: '' },
  error: { type: String, default: '' },
  submitting: { type: Boolean, default: false }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  registerId: props.defaultRegisterId || (props.registers[0]?.id || ''),
  openingCash: 500,
  cashierName: '',
  remark: ''
})

const selectedRegister = computed(() =>
  props.registers.find(item => item.id === form.registerId) || null)

function submit() {
  emit('submit', {
    registerId: form.registerId,
    openingCash: Number(form.openingCash) || 0,
    cashierName: form.cashierName.trim(),
    remark: form.remark.trim()
  })
}
</script>

<template>
  <ModalShell title="开班" :subtitle="`${storeName} · 同一收银台仅允许一个当班班次`" @close="emit('close')">
    <div class="pos-form-grid">
      <label class="pos-field span-2">
        <span class="pos-field-label">收银台</span>
        <select v-model="form.registerId" class="pos-select">
          <option v-for="item in registers" :key="item.id" :value="item.id">
            {{ item.name }} · {{ item.registerNo }}{{ item.status !== 'ACTIVE' ? '（停用）' : '' }}
          </option>
        </select>
        <span v-if="selectedRegister && selectedRegister.status !== 'ACTIVE'" class="pos-hint pos-danger-text">
          该收银台已停用，开班将被拒绝。
        </span>
      </label>
      <label class="pos-field">
        <span class="pos-field-label">备用金（元）</span>
        <input v-model.number="form.openingCash" class="pos-input" type="number" min="0" step="0.01" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">收银员</span>
        <input v-model="form.cashierName" class="pos-input" type="text" placeholder="默认取当前登录用户" />
      </label>
      <label class="pos-field span-2">
        <span class="pos-field-label">备注</span>
        <input v-model="form.remark" class="pos-input" type="text" placeholder="如：早班 / 交接说明" />
      </label>
    </div>
    <p v-if="error" class="pos-error">{{ error }}</p>
    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">开班写入当前班次备用金，交班时用于计算应缴现金。</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting || !form.registerId" @click="submit">
          {{ submitting ? '开班中…' : '确认开班' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
