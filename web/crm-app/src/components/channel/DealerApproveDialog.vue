<script setup>
import { reactive } from 'vue'
import { DEALER_LEVELS } from '../../constants'

const props = defineProps({
  dealer: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  decision: 'APPROVED',
  level: props.dealer?.level || 'BRONZE',
  comment: ''
})

function submit() {
  if (form.decision === 'REJECTED' && !form.comment.trim()) {
    return
  }
  emit('submit', { ...form })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(560px, 96vw);" role="dialog" aria-modal="true" aria-label="经销商准入审批">
      <header class="crm-drawer-head">
        <div>
          <h2>准入审批</h2>
          <p class="crm-drawer-sub">{{ dealer?.name }} · {{ dealer?.no }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-mini-list" style="margin-bottom: 14px;">
          <div class="crm-mini-row"><span>申请等级</span><span>{{ dealer?.level }}</span></div>
          <div class="crm-mini-row"><span>信用额度 / 保证金</span><span>{{ dealer?.creditLimit }} / {{ dealer?.deposit }}</span></div>
          <div class="crm-mini-row"><span>联系人</span><span>{{ dealer?.contact }} {{ dealer?.phone }}</span></div>
        </div>
        <div class="crm-form-grid">
          <label class="crm-field">
            <span class="crm-field-label">审批结论</span>
            <select v-model="form.decision" class="crm-select" aria-label="审批结论">
              <option value="APPROVED">通过准入</option>
              <option value="REJECTED">驳回申请</option>
            </select>
          </label>
          <label v-if="form.decision === 'APPROVED'" class="crm-field">
            <span class="crm-field-label">授予等级</span>
            <select v-model="form.level" class="crm-select" aria-label="授予等级">
              <option v-for="item in DEALER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">{{ form.decision === 'REJECTED' ? '驳回原因 *' : '审批意见' }}</span>
            <textarea v-model="form.comment" class="crm-textarea" rows="3" aria-label="审批意见"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">通过后按授予等级应用折扣下限、返利比例与账期；驳回原因将同步至渠道门户。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn primary"
          type="button"
          :disabled="submitting || (form.decision === 'REJECTED' && !form.comment.trim())"
          @click="submit"
        >
          {{ submitting ? '提交中…' : form.decision === 'APPROVED' ? '确认通过' : '确认驳回' }}
        </button>
      </footer>
    </div>
  </div>
</template>
