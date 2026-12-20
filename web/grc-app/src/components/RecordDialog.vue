<script setup>
// 法务 / 审计通用办理弹窗：字段由调用方声明，提交逻辑由父组件注入
import { reactive, ref } from 'vue'

const props = defineProps({
  title: { type: String, default: '办理' },
  description: { type: String, default: '' },
  fields: { type: Array, default: () => [] },
  summary: { type: Array, default: () => [] },
  submitText: { type: String, default: '提交' },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const form = reactive({})
props.fields.forEach(field => {
  form[field.key] = field.value ?? (field.type === 'number' ? 0 : '')
})

const error = ref('')
const submitting = ref(false)

async function submit() {
  const missing = props.fields.find(
    field => field.required && String(form[field.key] ?? '').trim() === ''
  )
  if (missing) {
    error.value = `请填写${missing.label}`
    return
  }
  error.value = ''
  submitting.value = true
  try {
    const result = await props.submitHandler({ ...form })
    emit('submitted', result)
  } catch (e) {
    error.value = e.message || '提交失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="grc-overlay" role="dialog" aria-modal="true" :aria-label="title">
    <div class="grc-dialog">
      <header class="grc-dialog-head">
        <div>
          <h2>{{ title }}</h2>
          <p v-if="description">{{ description }}</p>
        </div>
        <button class="grc-dialog-close" type="button" aria-label="关闭" @click="emit('close')">
          ×
        </button>
      </header>
      <div class="grc-dialog-body">
        <p v-if="error" class="grc-dialog-error" role="alert">{{ error }}</p>
        <div v-if="summary.length" class="grc-dialog-summary">
          <div v-for="item in summary" :key="item.label">
            <span>{{ item.label }}</span>
            <strong>{{ item.value }}</strong>
          </div>
        </div>
        <div class="grc-form-grid">
          <label
            v-for="field in fields"
            :key="field.key"
            class="grc-field"
            :class="{ 'span-2': field.wide || field.type === 'textarea' }"
          >
            <span class="grc-field-label" :class="{ 'grc-required': field.required }">
              {{ field.label }}
            </span>
            <select
              v-if="field.type === 'select'"
              v-model="form[field.key]"
              class="grc-select"
              :aria-label="field.label"
            >
              <option v-for="option in field.options || []" :key="option.value" :value="option.value">
                {{ option.label }}
              </option>
            </select>
            <textarea
              v-else-if="field.type === 'textarea'"
              v-model="form[field.key]"
              class="grc-textarea"
              :placeholder="field.placeholder || ''"
              :aria-label="field.label"
            ></textarea>
            <input
              v-else
              v-model="form[field.key]"
              class="grc-input"
              :type="field.type || 'text'"
              :min="field.min"
              :max="field.max"
              :placeholder="field.placeholder || ''"
              :aria-label="field.label"
            />
            <span v-if="field.hint" class="grc-form-hint">{{ field.hint }}</span>
          </label>
        </div>
      </div>
      <footer class="grc-dialog-foot">
        <span class="grc-muted" style="font-size: 11px;">提交后由服务端按权限与状态二次校验</span>
        <div style="display: flex; gap: 8px;">
          <button class="grc-btn" type="button" :disabled="submitting" @click="emit('close')">
            取消
          </button>
          <button class="grc-btn primary" type="button" :disabled="submitting" @click="submit">
            {{ submitting ? '提交中…' : submitText }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
