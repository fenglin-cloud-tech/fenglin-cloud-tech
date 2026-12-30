<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import { EVALUATION_DIMENSIONS } from '../../constants'
import { evaluationLevel } from '../../format'

const props = defineProps({
  supplier: { type: Object, required: true },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const now = new Date()
const defaultPeriod = `${now.getFullYear()}-Q${Math.floor(now.getMonth() / 3) + 1}`

const form = reactive({
  period: defaultPeriod,
  quality: Number(props.supplier.performance?.dimensions?.quality) || 85,
  delivery: Number(props.supplier.performance?.dimensions?.delivery) || 85,
  price: Number(props.supplier.performance?.dimensions?.price) || 85,
  service: Number(props.supplier.performance?.dimensions?.service) || 85,
  comment: ''
})

const error = ref('')
const saving = ref(false)

const score = computed(() =>
  Math.round((form.delivery * 0.3 + form.quality * 0.3 + form.price * 0.2 + form.service * 0.2) * 10) / 10)
const level = computed(() => evaluationLevel(score.value))

async function submit() {
  error.value = ''
  const values = [form.quality, form.delivery, form.price, form.service]
  if (values.some(value => !Number.isFinite(Number(value)) || Number(value) < 0 || Number(value) > 100)) {
    error.value = '各维度评分需在 0-100 之间'
    return
  }
  if (!form.period.trim()) {
    error.value = '请填写评估周期'
    return
  }
  if (!form.comment.trim()) {
    error.value = '请填写评估结论与改进建议'
    return
  }
  saving.value = true
  try {
    const saved = await props.submitHandler({ ...form })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || '绩效评估提交失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="scm-overlay" role="dialog" aria-modal="true" aria-label="供应商绩效评估">
    <div class="scm-dialog">
      <header class="scm-dialog-head">
        <div>
          <h2>供应商绩效评估</h2>
          <p>按交付 30% · 质量 30% · 价格 20% · 服务 20% 加权评分，自动生成评级并回写供应商等级。</p>
        </div>
        <button class="scm-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="scm-dialog-body">
        <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>

        <div class="scm-dialog-summary">
          <div><span>供应商</span><strong>{{ supplier.name }}</strong></div>
          <div><span>当前等级</span><strong><StatusBadge kind="grade" :value="supplier.grade" /></strong></div>
          <div><span>上期评分</span><strong class="scm-num">{{ supplier.performance?.score ? supplier.performance.score.toFixed(1) : '—' }}</strong></div>
        </div>

        <label class="scm-field" style="margin-bottom: 14px;">
          <span class="scm-field-label scm-required">评估周期</span>
          <input v-model="form.period" class="scm-input" placeholder="如 2026-Q4" />
        </label>

        <div class="scm-score-preview">
          <div>
            <span>加权总分</span>
            <strong>{{ score.toFixed(1) }}</strong>
          </div>
          <div>
            <span>综合评级</span>
            <strong><StatusBadge kind="level" :value="level" /></strong>
          </div>
          <p>评级口径：≥90 A+ 级、≥80 A 级、≥70 B 级、≥60 C 级，其余 D 级；评级将同步更新供应商等级。</p>
        </div>

        <div class="scm-dimension-inputs">
          <label v-for="dimension in EVALUATION_DIMENSIONS" :key="dimension.key" class="scm-field">
            <span class="scm-field-label">{{ dimension.label }}评分（权重 {{ Math.round(dimension.weight * 100) }}%）</span>
            <input
              v-model.number="form[dimension.key]"
              class="scm-input"
              type="number"
              min="0"
              max="100"
              step="1"
            />
            <input v-model.number="form[dimension.key]" type="range" min="0" max="100" step="1" class="scm-range" :aria-label="`${dimension.label}评分`" />
          </label>
        </div>

        <label class="scm-field">
          <span class="scm-field-label scm-required">评估结论与改进建议</span>
          <textarea v-model="form.comment" class="scm-textarea" placeholder="说明本周期表现、问题与改进计划" />
        </label>
      </div>

      <footer class="scm-dialog-foot">
        <span class="scm-muted" style="font-size: 11px;">提交后写入评估记录，并更新供应商绩效与评级。</span>
        <div class="scm-dialog-actions">
          <button class="scm-btn" type="button" @click="emit('close')">取消</button>
          <button class="scm-btn primary" type="button" :disabled="saving" @click="submit">
            {{ saving ? '提交中…' : '提交评估' }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
