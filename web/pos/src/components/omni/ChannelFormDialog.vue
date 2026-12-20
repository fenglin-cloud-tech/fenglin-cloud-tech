<script setup>
import { reactive } from 'vue'
import ModalShell from '../ModalShell.vue'
import { OMNI_CHANNEL_TYPES } from '../../constants'

defineProps({
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  channelCode: '',
  channelName: '',
  channelType: 'THIRD_PARTY',
  status: 'ACTIVE',
  remark: ''
})

function submit() {
  emit('submit', {
    channelCode: form.channelCode.trim(),
    channelName: form.channelName.trim(),
    channelType: form.channelType,
    status: form.status,
    remark: form.remark.trim()
  })
}
</script>

<template>
  <ModalShell title="新增全渠道" subtitle="渠道编码租户内唯一，用于外部订单幂等接入" @close="emit('close')">
    <div class="pos-form-grid">
      <label class="pos-field">
        <span class="pos-field-label">渠道编码 *</span>
        <input v-model="form.channelCode" class="pos-input" type="text" placeholder="如：JD / XIAOHONGSHU" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">渠道名称 *</span>
        <input v-model="form.channelName" class="pos-input" type="text" placeholder="如：京东到家" />
      </label>
      <label class="pos-field">
        <span class="pos-field-label">渠道类型</span>
        <select v-model="form.channelType" class="pos-select">
          <option v-for="item in OMNI_CHANNEL_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </label>
      <label class="pos-field">
        <span class="pos-field-label">状态</span>
        <select v-model="form.status" class="pos-select">
          <option value="ACTIVE">启用</option>
          <option value="INACTIVE">停用</option>
        </select>
      </label>
      <label class="pos-field span-2">
        <span class="pos-field-label">说明</span>
        <input v-model="form.remark" class="pos-input" type="text" placeholder="对接方式 / 订单拉取周期" />
      </label>
    </div>
    <p v-if="error" class="pos-error">{{ error }}</p>
    <template #footer>
      <span class="pos-muted" style="font-size: 11.5px;">渠道接入后可接收外部订单并路由到门店履约</span>
      <div class="pos-actions">
        <button class="pos-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="pos-btn primary"
          type="button"
          :disabled="submitting || !form.channelCode.trim() || !form.channelName.trim()"
          @click="submit"
        >{{ submitting ? '接入中…' : '接入渠道' }}</button>
      </div>
    </template>
  </ModalShell>
</template>
