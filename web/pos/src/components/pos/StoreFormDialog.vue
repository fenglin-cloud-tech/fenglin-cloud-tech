<script setup>
import { reactive } from 'vue'
import ModalShell from '../ModalShell.vue'

defineProps({
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: '',
  storeNo: '',
  region: '',
  address: '',
  contactName: '',
  contactPhone: '',
  status: 'ACTIVE',
  remark: ''
})

function submit() {
  emit('submit', {
    name: form.name.trim(),
    storeNo: form.storeNo.trim(),
    region: form.region.trim(),
    address: form.address.trim(),
    contactName: form.contactName.trim(),
    contactPhone: form.contactPhone.trim(),
    status: form.status,
    remark: form.remark.trim()
  })
}
</script>

<template>
  <ModalShell title="新建门店" subtitle="门店编号为空时由后端自动生成" @close="emit('close')">
    <div class="pos-form-grid">
      <label class="pos-field span-2">
        <span class="pos-field-label">门店名称 *</span>
        <input v-model="form.name" class="pos-input" type="text" placeholder="如：丰麟生活 · 南京西路店" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">门店编号</span>
        <input v-model="form.storeNo" class="pos-input" type="text" placeholder="留空自动生成" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">区域</span>
        <input v-model="form.region" class="pos-input" type="text" placeholder="如：华东 · 上海" />
      </label>
      <label class="pos-field span-2">
        <span class="pos-field-label">地址</span>
        <input v-model="form.address" class="pos-input" type="text" placeholder="门店详细地址" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">联系人</span>
        <input v-model="form.contactName" class="pos-input" type="text" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">联系电话</span>
        <input v-model="form.contactPhone" class="pos-input" type="text" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">状态</span>
        <select v-model="form.status" class="pos-select">
          <option value="ACTIVE">营业中</option>
          <option value="INACTIVE">已停业</option>
        </select>
      </label>
      <label class="pos-field">
        <span class="pos-field-label">备注</span>
        <input v-model="form.remark" class="pos-input" type="text" />
      </label>
    </div>
    <p v-if="error" class="pos-error">{{ error }}</p>
    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">门店创建后可继续新增收银台并开班</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button class="pos-btn primary" type="button" :disabled="submitting || !form.name.trim()" @click="submit">
          {{ submitting ? '创建中…' : '创建门店' }}
        </button>
      </div>
    </template>
  </ModalShell>
</template>
