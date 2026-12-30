<script setup>
import { reactive, ref } from 'vue'
import FacilityDialog from './FacilityDialog.vue'
import { today } from '../../format'

const props = defineProps({
  gates: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const form = reactive({
  name: '',
  company: '',
  phone: '',
  host: '',
  hostDept: '',
  purpose: '业务来访',
  visitDate: today(),
  visitTime: '10:00',
  gate: props.gates[0] || '张江 1F 访客通道',
  companions: 0,
  remark: ''
})

const saving = ref(false)
const error = ref('')

async function submit() {
  if (!form.name.trim() || !form.company.trim() || !form.host.trim()) {
    error.value = '请填写访客姓名、单位与接待人'
    return
  }
  if (!form.visitDate || !form.visitTime) {
    error.value = '请选择来访日期与时间'
    return
  }
  saving.value = true
  error.value = ''
  try {
    const result = await props.submitHandler({
      ...form,
      name: form.name.trim(),
      company: form.company.trim(),
      host: form.host.trim()
    })
    emit('submitted', result)
  } catch (e) {
    error.value = e.message || '访客预约登记失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <FacilityDialog
    title="访客预约登记"
    subtitle="登记后进入待审批，审批通过生成访客码与通行凭证"
    submit-text="提交登记"
    :submitting="saving"
    :error="error"
    @close="emit('close')"
    @submit="submit"
  >
    <div class="eam-form-grid">
      <label class="eam-field">
        <span class="eam-field-label eam-required">访客姓名</span>
        <input v-model="form.name" class="eam-input" type="text" placeholder="如：郭晓" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label eam-required">访客单位</span>
        <input v-model="form.company" class="eam-input" type="text" placeholder="如：杭州云启科技有限公司" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">联系电话</span>
        <input v-model="form.phone" class="eam-input" type="text" placeholder="手机号或分机号" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label eam-required">接待人</span>
        <input v-model="form.host" class="eam-input" type="text" placeholder="如：陈涛" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">接待部门</span>
        <input v-model="form.hostDept" class="eam-input" type="text" placeholder="如：平台研发部" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">来访事由</span>
        <input v-model="form.purpose" class="eam-input" type="text" placeholder="如：技术方案交流" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label eam-required">来访日期</span>
        <input v-model="form.visitDate" class="eam-input" type="date" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label eam-required">来访时间</span>
        <input v-model="form.visitTime" class="eam-input" type="time" step="900" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">通行门岗</span>
        <select v-model="form.gate" class="eam-select">
          <option v-for="gate in gates" :key="gate" :value="gate">{{ gate }}</option>
        </select>
      </label>
      <label class="eam-field">
        <span class="eam-field-label">随行人数</span>
        <input v-model.number="form.companions" class="eam-input" type="number" min="0" max="20" />
      </label>
      <label class="eam-field span-2">
        <span class="eam-field-label">备注</span>
        <textarea v-model="form.remark" class="eam-textarea" placeholder="可填写接待安排、携带物品等"></textarea>
      </label>
    </div>
  </FacilityDialog>
</template>
