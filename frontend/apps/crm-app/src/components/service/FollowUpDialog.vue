<script setup>
import { reactive } from 'vue'
import { VISIT_RESULTS } from '../../constants'

const props = defineProps({
  request: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  result: 'RESOLVED',
  satisfaction: 5,
  comment: ''
})

function submit() {
  emit('submit', {
    result: form.result,
    satisfaction: Number(form.satisfaction),
    comment: form.comment
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(560px, 96vw);" role="dialog" aria-modal="true" aria-label="登记回访">
      <header class="crm-drawer-head">
        <div>
          <h2>登记回访与满意度</h2>
          <p class="crm-drawer-sub">{{ request?.no }} · {{ request?.accountName }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field">
            <span class="crm-field-label">回访结果</span>
            <select v-model="form.result" class="crm-select" aria-label="回访结果">
              <option v-for="item in VISIT_RESULTS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">满意度评分（1-5）*</span>
            <select v-model.number="form.satisfaction" class="crm-select" aria-label="满意度评分">
              <option :value="5">5 · 非常满意</option>
              <option :value="4">4 · 满意</option>
              <option :value="3">3 · 一般</option>
              <option :value="2">2 · 不满意</option>
              <option :value="1">1 · 非常不满意</option>
            </select>
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">客户反馈</span>
            <textarea v-model="form.comment" class="crm-textarea" rows="3" aria-label="客户反馈"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">满意度 1-2 分将进入服务质量复盘；回访记录同步至服务记录与客户 360 时间线。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn copper" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '提交中…' : '保存回访' }}
        </button>
      </footer>
    </div>
  </div>
</template>
