<script setup>
import { reactive } from 'vue'
import ModalShell from '../ModalShell.vue'

defineProps({
  storeName: { type: String, default: '' },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  registerNo: '',
  name: '',
  status: 'ACTIVE',
  remark: ''
})

function submit() {
  emit('submit', {
    registerNo: form.registerNo.trim(),
    name: form.name.trim(),
    status: form.status,
    remark: form.remark.trim()
  })
}
</script>

<template>
  <ModalShell title="新增收银台" :subtitle="`${storeName} · 收银台编号门店内唯一`" @close="emit('close')">
    <div class="pos-form-grid">
      <label class="pos-field">
        <span class="pos-field-label">收银台编号 *</span>
        <input v-model="form.registerNo" class="pos-input" type="text" placeholder="如：SH-001-03" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">收银台名称 *</span>
        <input v-model="form.name" class="pos-input" type="text" placeholder="如：3 号收银台" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">状态</span>
        <select v-model="form.status" class="pos-select">
          <option value="ACTIVE">启用</option>
          <option value="INACTIVE">停用</option>
        </select>
      </label>
      <label class="pos-field">
        <span class="pos-field-label">备注</span>
        <input v-model="form.remark" class="pos-input" type="text" placeholder="如：支持扫码枪 / 自助收银" />
      </label>
    </div>
    <p v-if="error" class="pos-error">{{ error }}</p>
    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">新增后可立即开班并接入收银工作台</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="pos-btn primary"
          type="button"
          :disabled="submitting || !form.registerNo.trim() || !form.name.trim()"
          @click="submit"
        >{{ submitting ? '创建中…' : '创建收银台' }}</button>
      </div>
    </template>
  </ModalShell>
</template>
