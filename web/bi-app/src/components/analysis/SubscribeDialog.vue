<script setup>
import { ref, watch } from 'vue'
import { REPORT_FORMATS, REPORT_FREQUENCIES } from '../../constants'

const props = defineProps({
  open: { type: Boolean, default: false },
  submitting: { type: Boolean, default: false },
  report: { type: Object, default: null }
})

const emit = defineEmits(['close', 'submit'])

const frequency = ref('MONTHLY')
const time = ref('09:00')
const recipients = ref('')
const format = ref('CSV')
const error = ref('')

watch(() => props.open, value => {
  if (value) {
    frequency.value = 'MONTHLY'
    time.value = '09:00'
    recipients.value = props.report?.owner ? `${props.report.owner}` : ''
    format.value = 'CSV'
    error.value = ''
  }
})

function submit() {
  if (!recipients.value.trim()) {
    error.value = '请填写订阅接收人或接收组'
    return
  }
  error.value = ''
  emit('submit', {
    frequency: frequency.value,
    time: time.value,
    recipients: recipients.value.trim(),
    format: format.value
  })
}
</script>

<template>
  <div v-if="open" class="bi-modal-mask" @click.self="emit('close')">
    <div class="bi-modal" role="dialog" aria-modal="true" aria-label="订阅定时报表">
      <header class="bi-modal-head">
        <div>
          <h3>订阅定时报表</h3>
          <p>{{ report?.name }} · 按计划生成并推送到接收人邮箱</p>
        </div>
        <button class="bi-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>
      <div class="bi-modal-body">
        <div class="bi-form-grid">
          <label class="bi-field">
            <span>推送频率</span>
            <select v-model="frequency">
              <option v-for="item in REPORT_FREQUENCIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="bi-field">
            <span>推送时间</span>
            <input v-model="time" type="time" />
          </label>
        </div>
        <label class="bi-field">
          <span>接收人 / 接收组</span>
          <input v-model="recipients" type="text" placeholder="例如：经管会 / 财务BP，用逗号分隔" />
        </label>
        <label class="bi-field">
          <span>附件格式</span>
          <select v-model="format">
            <option v-for="item in REPORT_FORMATS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <p class="bi-muted">订阅任务由平台调度中心执行，失败会自动重试并通知报表负责人。</p>
        <p v-if="error" class="bi-error-text">{{ error }}</p>
      </div>
      <footer class="bi-modal-foot">
        <button class="bi-btn ghost" type="button" :disabled="submitting" @click="emit('close')">取消</button>
        <button class="bi-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '创建中…' : '创建订阅' }}
        </button>
      </footer>
    </div>
  </div>
</template>
