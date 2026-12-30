<script setup>
import { reactive } from 'vue'
import { SERVICE_RESOLUTION_TYPES } from '../../constants'

const props = defineProps({
  request: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  resolutionType: 'REMOTE',
  solution: ''
})

function submit() {
  if (!form.solution.trim()) {
    return
  }
  emit('submit', { ...form })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(600px, 96vw);" role="dialog" aria-modal="true" aria-label="登记解决方案">
      <header class="crm-drawer-head">
        <div>
          <h2>登记解决</h2>
          <p class="crm-drawer-sub">{{ request?.no }} · {{ request?.accountName }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field">
            <span class="crm-field-label">处理方式</span>
            <select v-model="form.resolutionType" class="crm-select" aria-label="处理方式">
              <option v-for="item in SERVICE_RESOLUTION_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">解决方案 *</span>
            <textarea
              v-model="form.solution"
              class="crm-textarea"
              rows="4"
              aria-label="解决方案"
              placeholder="描述根因、处理过程与验证结果"
            ></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">登记后工单状态更新为「已解决」，SLA 达标情况按解决时间与解决时限自动判定。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn copper" type="button" :disabled="submitting || !form.solution.trim()" @click="submit">
          {{ submitting ? '提交中…' : '确认解决' }}
        </button>
      </footer>
    </div>
  </div>
</template>
