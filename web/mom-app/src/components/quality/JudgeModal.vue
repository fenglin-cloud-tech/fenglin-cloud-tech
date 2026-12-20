<script setup>
import { computed, inject, reactive, ref } from 'vue'
import ModalShell from '../ModalShell.vue'
import { integer } from '../../format'

const props = defineProps({
  inspection: { type: Object, required: true }
})

const emit = defineEmits(['close', 'judged'])
const { client, showToast } = inject('mom')

const form = reactive({
  decision: 'PASS',
  rejectQty: props.inspection.rejectQty || 0,
  comment: ''
})
const busy = ref(false)
const error = ref('')

const decisions = [
  { value: 'PASS', label: '合格接收', hint: '不良数在 Ac 范围内，判定合格' },
  { value: 'CONCESSION', label: '让步接收', hint: '需说明让步条件与客户同意依据' },
  { value: 'FAIL', label: '不合格', hint: '触发 NCR 与批次隔离流程' }
]

const acceptQty = computed(() => Math.max(0, Number(props.inspection.sampleSize || 0) - Number(form.rejectQty || 0)))

async function submit() {
  if (form.decision === 'CONCESSION' && !form.comment.trim()) {
    error.value = '让步接收需填写让步条件与依据'
    return
  }
  busy.value = true
  error.value = ''
  try {
    await client.value.judgeInspection(props.inspection.id, {
      decision: form.decision,
      rejectQty: Number(form.rejectQty || 0),
      acceptQty: acceptQty.value,
      comment: form.comment
    })
    showToast(`${props.inspection.inspectionNo} 判定完成：${decisions.find(item => item.value === form.decision)?.label}`)
    emit('judged')
  } catch (e) {
    error.value = e.message || '判定提交失败'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <ModalShell
    title="抽样判定"
    :subtitle="`${inspection.inspectionNo} · ${inspection.materialName} · 批次 ${inspection.batchNo}`"
    width="620px"
    @close="emit('close')"
  >
    <div class="mom-sample-strip">
      <div>
        <span>批量</span>
        <strong>{{ integer(inspection.lotSize) }}</strong>
      </div>
      <div>
        <span>抽样数</span>
        <strong>{{ integer(inspection.sampleSize) }}</strong>
      </div>
      <div>
        <span>AQL</span>
        <strong>{{ inspection.aql }}</strong>
      </div>
      <div>
        <span>当前 Ac / Re</span>
        <strong>{{ integer(inspection.acceptQty) }} / {{ integer(inspection.rejectQty) }}</strong>
      </div>
    </div>

    <div class="mom-decision-grid">
      <button
        v-for="item in decisions"
        :key="item.value"
        class="mom-decision"
        :class="[`is-${item.value.toLowerCase()}`, { active: form.decision === item.value }]"
        type="button"
        @click="form.decision = item.value"
      >
        <strong>{{ item.label }}</strong>
        <span>{{ item.hint }}</span>
      </button>
    </div>

    <div class="mom-form-grid" style="margin-top: 14px;">
      <label class="mom-field">
        <span>不良数</span>
        <input v-model="form.rejectQty" type="number" min="0" :max="inspection.sampleSize" />
      </label>
      <label class="mom-field">
        <span>合格数</span>
        <input :value="integer(acceptQty)" type="text" readonly />
      </label>
      <label class="mom-field mom-field-full">
        <span>判定说明</span>
        <textarea v-model="form.comment" rows="3" placeholder="填写判定依据、让步条件或不合格处理要求"></textarea>
      </label>
    </div>
    <p class="mom-form-hint">
      判定不合格会自动提示发起 NCR；让步接收需记录客户或授权人同意依据，判定结果写入检验单并进入批次追溯。
    </p>
    <p v-if="error" class="mom-form-error">{{ error }}</p>
    <template #footer>
      <button class="mom-btn" type="button" @click="emit('close')">取消</button>
      <button class="mom-btn primary" type="button" :disabled="busy" @click="submit">
        {{ busy ? '提交中…' : '提交判定' }}
      </button>
    </template>
  </ModalShell>
</template>
