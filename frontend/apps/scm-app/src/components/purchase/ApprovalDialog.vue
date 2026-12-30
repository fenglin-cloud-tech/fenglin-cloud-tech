<script setup>
import { reactive, ref } from 'vue'

const props = defineProps({
  title: { type: String, default: '采购审批' },
  description: { type: String, default: '' },
  summary: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const form = reactive({ decision: 'APPROVE', comment: '' })
const error = ref('')
const saving = ref(false)

async function submit() {
  error.value = ''
  if (!form.comment.trim()) {
    error.value = '请填写审批意见'
    return
  }
  saving.value = true
  try {
    const saved = await props.submitHandler({ ...form })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || '审批失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="scm-overlay" role="dialog" aria-modal="true" :aria-label="title">
    <div class="scm-dialog">
      <header class="scm-dialog-head">
        <div>
          <h2>{{ title }}</h2>
          <p>{{ description || '审批结果将记录审批人与意见，并同步至单据状态。' }}</p>
        </div>
        <button class="scm-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="scm-dialog-body">
        <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
        <div class="scm-dialog-summary">
          <div v-for="item in summary" :key="item.label">
            <span>{{ item.label }}</span>
            <strong :class="{ 'scm-num': item.numeric }">{{ item.value }}</strong>
          </div>
        </div>

        <div class="scm-decision">
          <button
            class="scm-decision-option"
            :class="{ 'is-active': form.decision === 'APPROVE' }"
            type="button"
            @click="form.decision = 'APPROVE'"
          >
            <strong>审批通过</strong>
            <span>单据进入下一环节，可继续收货或转订单</span>
          </button>
          <button
            class="scm-decision-option is-danger"
            :class="{ 'is-active': form.decision === 'REJECT' }"
            type="button"
            @click="form.decision = 'REJECT'"
          >
            <strong>审批驳回</strong>
            <span>退回申请人修改或补充说明</span>
          </button>
        </div>

        <label class="scm-field">
          <span class="scm-field-label scm-required">审批意见</span>
          <textarea v-model="form.comment" class="scm-textarea" placeholder="填写审批依据、预算科目或驳回原因" />
        </label>
      </div>

      <footer class="scm-dialog-foot">
        <span class="scm-muted" style="font-size: 11px;">审批口径：金额、预算、供应商状态与交付计划。</span>
        <div class="scm-dialog-actions">
          <button class="scm-btn" type="button" @click="emit('close')">取消</button>
          <button
            class="scm-btn"
            :class="form.decision === 'APPROVE' ? 'primary' : 'danger'"
            type="button"
            :disabled="saving"
            @click="submit"
          >
            {{ saving ? '提交中…' : (form.decision === 'APPROVE' ? '确认通过' : '确认驳回') }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
