<script setup>
import { computed, reactive, ref } from 'vue'
import { today } from '../format'

const props = defineProps({
  categories: { type: Array, default: () => [] },
  locations: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const form = reactive({
  name: '',
  departmentId: '',
  owner: '周敏',
  plannedDate: today(),
  remark: ''
})

const saving = ref(false)
const error = ref('')

const scopeText = computed(() => {
  const department = props.departments.find(item => item.id === form.departmentId)
  return department ? `${department.name}（部门范围内资产）` : '全公司未处置资产'
})

async function submit() {
  if (!form.name.trim()) {
    error.value = '请填写盘点计划名称'
    return
  }
  if (!form.plannedDate) {
    error.value = '请选择计划盘点日期'
    return
  }
  saving.value = true
  error.value = ''
  try {
    const department = props.departments.find(item => item.id === form.departmentId)
    const plan = await props.submitHandler({
      ...form,
      name: form.name.trim(),
      departmentName: department?.name || ''
    })
    emit('submitted', plan)
  } catch (e) {
    error.value = e.message || '盘点计划创建失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="eam-overlay" role="dialog" aria-modal="true" aria-label="新建盘点计划" @click.self="emit('close')">
    <div class="eam-dialog">
      <header class="eam-dialog-head">
        <div>
          <h2>新建盘点计划</h2>
          <p>按分类、部门与地点筛选范围，系统自动生成盘点任务</p>
        </div>
        <button class="eam-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="eam-dialog-body">
        <p v-if="error" class="eam-dialog-error" role="alert">{{ error }}</p>

        <div class="eam-form-grid">
          <label class="eam-field span-2">
            <span class="eam-field-label eam-required">计划名称</span>
            <input v-model="form.name" class="eam-input" type="text" placeholder="如：2027 年 Q1 生产设备专项盘点" />
          </label>

          <label class="eam-field">
            <span class="eam-field-label">盘点范围（部门）</span>
            <select v-model="form.departmentId" class="eam-select">
              <option value="">全部部门</option>
              <option v-for="item in departments" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="eam-field">
            <span class="eam-field-label">计划日期</span>
            <input v-model="form.plannedDate" class="eam-input" type="date" />
          </label>

          <label class="eam-field">
            <span class="eam-field-label">盘点负责人</span>
            <input v-model="form.owner" class="eam-input" type="text" placeholder="盘点小组负责人" />
          </label>
          <div class="eam-field">
            <span class="eam-field-label">范围预览</span>
            <span class="eam-form-hint" style="padding-top: 8px;">{{ scopeText }}</span>
          </div>

          <label class="eam-field span-2">
            <span class="eam-field-label">备注</span>
            <textarea v-model="form.remark" class="eam-textarea" placeholder="盘点要求、时间安排与注意事项"></textarea>
          </label>
        </div>

        <div class="eam-inline-note" style="margin-top: 14px;">
          <span aria-hidden="true">◆</span>
          <span>计划创建后状态为「待开始」，录入首个盘点结果后自动进入「盘点中」。</span>
        </div>
      </div>

      <footer class="eam-dialog-foot">
        <span class="eam-form-hint">已报废资产不参与盘点</span>
        <div style="display: flex; gap: 8px;">
          <button class="eam-btn" type="button" @click="emit('close')">取消</button>
          <button class="eam-btn primary" type="button" :disabled="saving" @click="submit">
            {{ saving ? '创建中…' : '创建计划' }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
