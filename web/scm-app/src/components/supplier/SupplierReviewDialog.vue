<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import { compactCurrency, percent } from '../../format'

const props = defineProps({
  supplier: { type: Object, required: true },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const form = reactive({
  decision: 'APPROVE',
  comment: ''
})

const error = ref('')
const saving = ref(false)

const pendingQualifications = computed(() =>
  (props.supplier.qualifications || []).filter(item => item.status !== 'VALID'))

async function submit() {
  error.value = ''
  if (!form.comment.trim()) {
    error.value = '请填写准入审核意见'
    return
  }
  if (form.decision === 'REJECT' && form.comment.trim().length < 6) {
    error.value = '驳回时请说明具体原因（不少于 6 个字）'
    return
  }
  saving.value = true
  try {
    const saved = await props.submitHandler({ ...form })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || '准入审核失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="scm-overlay" role="dialog" aria-modal="true" aria-label="供应商准入审核">
    <div class="scm-dialog">
      <header class="scm-dialog-head">
        <div>
          <h2>供应商准入审核</h2>
          <p>审核供应商资质、现场情况与付款条件，通过后纳入合格供方名录。</p>
        </div>
        <button class="scm-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="scm-dialog-body">
        <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>

        <div class="scm-dialog-summary">
          <div><span>供应商</span><strong>{{ supplier.name }}</strong></div>
          <div><span>编码</span><strong class="scm-num">{{ supplier.code }}</strong></div>
          <div><span>当前状态</span><strong><StatusBadge kind="supplier" :value="supplier.status" /></strong></div>
          <div><span>分类</span><strong>{{ supplier.category }}</strong></div>
          <div><span>资质</span><strong>{{ (supplier.qualifications || []).length }} 项</strong></div>
          <div><span>年度采购额</span><strong>{{ compactCurrency(supplier.metrics?.amountYtd) }}</strong></div>
        </div>

        <p v-if="pendingQualifications.length" class="scm-inline-note">
          注意：{{ pendingQualifications.length }} 项资质处于临期或过期状态（{{ pendingQualifications.map(item => item.name).join('、') }}），
          请确认整改计划后再通过。
        </p>
        <p class="scm-muted" style="font-size: 11.5px; margin-bottom: 12px;">
          准入提交时间 {{ supplier.admission?.submittedAt || '—' }} · 提交轮次第 {{ supplier.admission?.round || 1 }} 轮
          · 准时交付率 {{ percent(supplier.metrics?.onTimeRate) }}
        </p>

        <div class="scm-decision">
          <button
            class="scm-decision-option"
            :class="{ 'is-active': form.decision === 'APPROVE' }"
            type="button"
            @click="form.decision = 'APPROVE'"
          >
            <strong>通过准入</strong>
            <span>纳入合格供方名录，可参与询价与下单</span>
          </button>
          <button
            class="scm-decision-option is-danger"
            :class="{ 'is-active': form.decision === 'REJECT' }"
            type="button"
            @click="form.decision = 'REJECT'"
          >
            <strong>驳回申请</strong>
            <span>退回采购员补充或整改后重新提交</span>
          </button>
        </div>

        <div v-if="form.decision === 'APPROVE'" class="scm-inline-note">
          准入通过后状态转为「已准入」，并发布 fl.scm.supplier.approved.v1；供应商等级与资质在档案中维护。
        </div>

        <label class="scm-field">
          <span class="scm-field-label scm-required">审核意见</span>
          <textarea
            v-model="form.comment"
            class="scm-textarea"
            :placeholder="form.decision === 'APPROVE' ? '说明资质核验、现场审核与准入结论' : '说明驳回原因与整改要求'"
          />
        </label>
      </div>

      <footer class="scm-dialog-foot">
        <span class="scm-muted" style="font-size: 11px;">审核结果将写入供应商准入记录，并通知采购员。</span>
        <div class="scm-dialog-actions">
          <button class="scm-btn" type="button" @click="emit('close')">取消</button>
          <button
            class="scm-btn"
            :class="form.decision === 'APPROVE' ? 'primary' : 'danger'"
            type="button"
            :disabled="saving"
            @click="submit"
          >
            {{ saving ? '提交中…' : (form.decision === 'APPROVE' ? '通过准入' : '驳回申请') }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
