<script setup>
import { ref } from 'vue'

const props = defineProps({
  title: { type: String, default: '立项审批' },
  subtitle: { type: String, default: '' },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const comment = ref('')
const decision = ref('APPROVE')

function submit() {
  emit('submit', { decision: decision.value, comment: comment.value.trim() })
}
</script>

<template>
  <div class="pm-modal-mask" role="presentation" @click.self="emit('close')">
    <div class="pm-modal" role="dialog" aria-modal="true">
      <header class="pm-modal-head">
        <h2>{{ title }}</h2>
        <p v-if="subtitle" class="pm-muted">{{ subtitle }}</p>
      </header>
      <div class="pm-modal-body">
        <label class="pm-field">
          <span class="pm-field-label">审批结论</span>
          <select v-model="decision" class="pm-select" aria-label="审批结论">
            <option value="APPROVE">通过</option>
            <option value="REJECT">驳回</option>
          </select>
        </label>
        <label class="pm-field">
          <span class="pm-field-label">审批意见</span>
          <textarea
            v-model="comment"
            class="pm-textarea"
            rows="3"
            placeholder="填写审批意见，驳回时请说明原因"
            aria-label="审批意见"
          ></textarea>
        </label>
        <p v-if="error" class="pm-error">{{ error }}</p>
      </div>
      <footer class="pm-modal-foot">
        <button class="pm-btn" type="button" @click="emit('close')">取消</button>
        <button class="pm-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '提交中…' : (decision === 'APPROVE' ? '通过审批' : '驳回申请') }}
        </button>
      </footer>
    </div>
  </div>
</template>
