<script setup>
import { computed, reactive, ref } from 'vue'
import FacilityDialog from './FacilityDialog.vue'
import { WORK_ORDER_TYPES } from '../../constants'

const props = defineProps({
  buildings: { type: Array, default: () => [] },
  defaults: { type: Object, default: () => ({}) },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const form = reactive({
  type: props.defaults.type || 'REPAIR',
  title: '',
  buildingId: props.defaults.buildingId || props.buildings[0]?.id || '',
  location: '',
  priority: 'MEDIUM',
  reporter: props.defaults.reporter || '',
  reporterDept: '',
  description: ''
})

const saving = ref(false)
const error = ref('')

const selectedBuilding = computed(
  () => props.buildings.find(item => item.id === form.buildingId) || null
)

async function submit() {
  if (!form.title.trim()) {
    error.value = '请填写工单标题'
    return
  }
  if (!form.location.trim()) {
    error.value = '请填写位置'
    return
  }
  saving.value = true
  error.value = ''
  try {
    const result = await props.submitHandler({
      ...form,
      title: form.title.trim(),
      location: form.location.trim(),
      buildingName: selectedBuilding.value?.name || ''
    })
    emit('submitted', result)
  } catch (e) {
    error.value = e.message || '物业工单创建失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <FacilityDialog
    title="新建物业工单"
    subtitle="报修 / 保洁 / 安保统一受理，按优先级约定响应时限"
    submit-text="提交工单"
    :submitting="saving"
    :error="error"
    @close="emit('close')"
    @submit="submit"
  >
    <div class="eam-form-grid">
      <div class="eam-field span-2">
        <span class="eam-field-label">工单类型</span>
        <div class="eam-type-picker">
          <button
            v-for="item in WORK_ORDER_TYPES"
            :key="item.value"
            class="eam-type-option"
            :class="{ active: form.type === item.value }"
            type="button"
            @click="form.type = item.value"
          >
            {{ item.label }}
          </button>
        </div>
      </div>

      <label class="eam-field span-2">
        <span class="eam-field-label eam-required">工单标题</span>
        <input v-model="form.title" class="eam-input" type="text" placeholder="如：12F 茶水间净水器漏水" />
      </label>

      <label class="eam-field">
        <span class="eam-field-label">楼宇</span>
        <select v-model="form.buildingId" class="eam-select">
          <option v-for="building in buildings" :key="building.id" :value="building.id">
            {{ building.name }}
          </option>
        </select>
      </label>
      <label class="eam-field">
        <span class="eam-field-label eam-required">位置</span>
        <input v-model="form.location" class="eam-input" type="text" placeholder="如：12F 茶水间" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">优先级</span>
        <select v-model="form.priority" class="eam-select">
          <option value="HIGH">紧急（4 小时响应）</option>
          <option value="MEDIUM">一般（24 小时响应）</option>
          <option value="LOW">低（72 小时响应）</option>
        </select>
      </label>
      <label class="eam-field">
        <span class="eam-field-label">报修人</span>
        <input v-model="form.reporter" class="eam-input" type="text" placeholder="如：周敏" />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">报修部门</span>
        <input v-model="form.reporterDept" class="eam-input" type="text" placeholder="如：行政管理部" />
      </label>
      <label class="eam-field span-2">
        <span class="eam-field-label">问题描述</span>
        <textarea v-model="form.description" class="eam-textarea" placeholder="请描述现场情况、影响范围与期望处理时间"></textarea>
      </label>
    </div>
  </FacilityDialog>
</template>
