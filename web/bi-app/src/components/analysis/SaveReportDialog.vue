<script setup>
import { ref, watch } from 'vue'

const props = defineProps({
  open: { type: Boolean, default: false },
  submitting: { type: Boolean, default: false },
  defaultName: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const name = ref('')
const description = ref('')
const error = ref('')

watch(() => props.open, value => {
  if (value) {
    name.value = props.defaultName || ''
    description.value = ''
    error.value = ''
  }
})

function submit() {
  if (!name.value.trim()) {
    error.value = '请填写报表名称'
    return
  }
  error.value = ''
  emit('submit', { name: name.value.trim(), description: description.value.trim() })
}
</script>

<template>
  <div v-if="open" class="bi-modal-mask" @click.self="emit('close')">
    <div class="bi-modal" role="dialog" aria-modal="true" aria-label="保存报表">
      <header class="bi-modal-head">
        <div>
          <h3>保存为报表</h3>
          <p>保存后可复用到报表列表，并配置订阅与定时推送。</p>
        </div>
        <button class="bi-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>
      <div class="bi-modal-body">
        <label class="bi-field">
          <span>报表名称</span>
          <input v-model="name" type="text" placeholder="例如：月度收入区域分析" />
        </label>
        <label class="bi-field">
          <span>报表说明</span>
          <textarea v-model="description" rows="3" placeholder="描述报表用途、口径与使用场景"></textarea>
        </label>
        <p v-if="error" class="bi-error-text">{{ error }}</p>
      </div>
      <footer class="bi-modal-foot">
        <button class="bi-btn ghost" type="button" :disabled="submitting" @click="emit('close')">取消</button>
        <button class="bi-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '保存中…' : '保存报表' }}
        </button>
      </footer>
    </div>
  </div>
</template>
