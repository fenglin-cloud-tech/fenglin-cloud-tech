<script setup>
import { reactive, ref } from 'vue'
import FacilityDialog from './FacilityDialog.vue'
import { today } from '../../format'

const props = defineProps({
  seat: { type: Object, required: true },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const form = reactive({
  assignee: '',
  employeeNo: '',
  department: '',
  assignedAt: today(),
  remark: ''
})

const saving = ref(false)
const error = ref('')

async function submit() {
  if (!form.assignee.trim()) {
    error.value = '请填写使用人姓名'
    return
  }
  saving.value = true
  error.value = ''
  try {
    const result = await props.submitHandler({
      ...form,
      assignee: form.assignee.trim()
    })
    emit('submitted', result)
  } catch (e) {
    error.value = e.message || '工位分配失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <FacilityDialog
    title="工位分配"
    :subtitle="`${seat.buildingName} · ${seat.floorName} · ${seat.roomName}`"
    submit-text="确认分配"
    :submitting="saving"
    :error="error"
    @close="emit('close')"
    @submit="submit"
  >
    <div class="eam-dialog-summary">
      <div>
        <span>工位编号</span>
        <strong>{{ seat.code }}</strong>
      </div>
      <div>
        <span>区域</span>
        <strong>{{ seat.zone || '—' }}</strong>
      </div>
      <div>
        <span>当前状态</span>
        <strong>{{ seat.status === 'RESERVED' ? '预留' : '空闲' }}</strong>
      </div>
    </div>

    <div class="eam-form-grid">
      <label class="eam-field">
        <span class="eam-field-label eam-required">使用人</span>
        <input v-model="form.assignee" class="eam-input" type="text" placeholder="如：陈涛" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">工号</span>
        <input v-model="form.employeeNo" class="eam-input" type="text" placeholder="如：FL20210018" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">所属部门</span>
        <input v-model="form.department" class="eam-input" type="text" placeholder="如：平台研发部" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">分配日期</span>
        <input v-model="form.assignedAt" class="eam-input" type="date" />
      </label>
      <label class="eam-field span-2">
        <span class="eam-field-label">备注</span>
        <textarea v-model="form.remark" class="eam-textarea" placeholder="可填写分配说明、随工位配置的设备等"></textarea>
      </label>
    </div>
  </FacilityDialog>
</template>
