<script setup>
import { computed, reactive, ref } from 'vue'
import FacilityDialog from './FacilityDialog.vue'

const props = defineProps({
  meter: { type: Object, required: true },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

function nowLocal() {
  const now = new Date()
  const pad = value => String(value).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}T${pad(
    now.getHours()
  )}:${pad(now.getMinutes())}`
}

const form = reactive({
  reading: props.meter.lastReading,
  readAt: nowLocal(),
  operator: ''
})

const saving = ref(false)
const error = ref('')

const previewUsage = computed(() => {
  const reading = Number(form.reading)
  if (!Number.isFinite(reading)) {
    return 0
  }
  return Math.round((reading - Number(props.meter.lastReading || 0)) * (Number(props.meter.multiplier) || 1) * 100) / 100
})

async function submit() {
  const reading = Number(form.reading)
  if (!Number.isFinite(reading) || reading < Number(props.meter.lastReading || 0)) {
    error.value = '本次抄表读数需大于等于上次读数'
    return
  }
  saving.value = true
  error.value = ''
  try {
    const result = await props.submitHandler({
      meterId: props.meter.id,
      reading,
      readAt: form.readAt.replace('T', ' '),
      operator: form.operator
    })
    emit('submitted', result)
  } catch (e) {
    error.value = e.message || '能耗抄表失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <FacilityDialog
    title="能耗抄表"
    subtitle="录入本次表计读数，系统按倍率计算本期用量"
    submit-text="确认抄表"
    :submitting="saving"
    :error="error"
    @close="emit('close')"
    @submit="submit"
  >
    <div class="eam-dialog-summary">
      <div>
        <span>表计编号</span>
        <strong>{{ meter.meterNo }}</strong>
      </div>
      <div>
        <span>上次读数</span>
        <strong>{{ meter.lastReading }} {{ meter.unit }}</strong>
      </div>
      <div>
        <span>倍率</span>
        <strong>× {{ meter.multiplier }}</strong>
      </div>
    </div>

    <div class="eam-form-grid">
      <label class="eam-field">
        <span class="eam-field-label eam-required">本次读数</span>
        <input v-model.number="form.reading" class="eam-input" type="number" step="0.01" :min="meter.lastReading" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">抄表时间</span>
        <input v-model="form.readAt" class="eam-input" type="datetime-local" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">抄表人</span>
        <input v-model="form.operator" class="eam-input" type="text" placeholder="如：物业工程组" />
      </label>
      <div class="eam-field">
        <span class="eam-field-label">本期用量（预览）</span>
        <div class="eam-meter-preview">
          <strong class="eam-num">{{ previewUsage }}</strong>
          <span>{{ meter.unit }}</span>
        </div>
      </div>
    </div>
  </FacilityDialog>
</template>
