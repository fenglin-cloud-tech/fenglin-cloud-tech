<script setup>
import { ref, watch } from 'vue'

const props = defineProps({
  open: { type: Boolean, default: false },
  submitting: { type: Boolean, default: false },
  metric: { type: Object, default: null }
})

const emit = defineEmits(['close', 'submit'])

const caliber = ref('')
const changeNote = ref('')
const error = ref('')

watch(() => props.open, value => {
  if (value) {
    caliber.value = props.metric?.caliber || ''
    changeNote.value = ''
    error.value = ''
  }
})

function submit() {
  if (!caliber.value.trim()) {
    error.value = '请填写统计口径'
    return
  }
  error.value = ''
  emit('submit', {
    caliber: caliber.value.trim(),
    changeNote: changeNote.value.trim() || '口径变更'
  })
}
</script>

<template>
  <div v-if="open" class="bi-modal-mask" @click.self="emit('close')">
    <div class="bi-modal" role="dialog" aria-modal="true" aria-label="登记指标新版本">
      <header class="bi-modal-head">
        <div>
          <h3>登记指标新版本</h3>
          <p>{{ metric?.name }} · 当前 {{ metric?.version }}，口径变化后由数据域自动递增版本</p>
        </div>
        <button class="bi-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>
      <div class="bi-modal-body">
        <label class="bi-field">
          <span>统计口径</span>
          <textarea v-model="caliber" rows="3" placeholder="描述统计范围、含税口径与结算方式"></textarea>
        </label>
        <label class="bi-field">
          <span>变更说明</span>
          <input v-model="changeNote" type="text" placeholder="例如：明确退款冲减口径" />
        </label>
        <p class="bi-muted">仅公式或口径变化时递增版本；改名不升版。</p>
        <p v-if="error" class="bi-error-text">{{ error }}</p>
      </div>
      <footer class="bi-modal-foot">
        <button class="bi-btn ghost" type="button" :disabled="submitting" @click="emit('close')">取消</button>
        <button class="bi-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '提交中…' : '提交新版本' }}
        </button>
      </footer>
    </div>
  </div>
</template>
