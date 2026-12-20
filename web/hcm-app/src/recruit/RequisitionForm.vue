<script setup>
import { computed, reactive, ref } from 'vue'
import { CANDIDATE_SOURCES, CHANNELS, PRIORITIES } from './constants'

const props = defineProps({
  departments: { type: Array, default: () => [] },
  positions: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'created'])

const today = new Date().toISOString().slice(0, 10)
const target = new Date()
target.setDate(target.getDate() + 45)

const values = reactive({
  title: '',
  departmentId: '',
  positionId: '',
  headcount: 1,
  priority: 'MEDIUM',
  channel: '社会招聘',
  location: '上海',
  owner: '徐婷',
  targetDate: target.toISOString().slice(0, 10),
  salaryRange: '',
  description: '',
  requirements: '',
  status: 'OPEN'
})

const errors = reactive({})
const submitting = ref(false)
const submitError = ref('')

const positionOptions = computed(() =>
  props.positions.filter(item => !values.departmentId || !item.departmentId || item.departmentId === values.departmentId))

function validate() {
  Object.keys(errors).forEach(key => delete errors[key])
  if (!values.title.trim()) {
    errors.title = '请填写招聘岗位名称'
  }
  if (!values.departmentId) {
    errors.departmentId = '请选择用人部门'
  }
  if (!Number(values.headcount) || Number(values.headcount) < 1) {
    errors.headcount = '招聘人数需大于 0'
  }
  if (!values.targetDate) {
    errors.targetDate = '请选择目标完成日期'
  }
  return Object.keys(errors).length === 0
}

async function submit() {
  if (submitting.value || !validate()) {
    return
  }
  submitting.value = true
  submitError.value = ''
  try {
    const department = props.departments.find(item => item.id === values.departmentId)
    const position = props.positions.find(item => item.id === values.positionId)
    const result = await props.submitHandler({
      ...values,
      title: values.title.trim(),
      headcount: Number(values.headcount),
      departmentName: department?.name || values.departmentId,
      positionName: position?.name || '',
      createdAt: today
    })
    emit('created', result)
  } catch (e) {
    submitError.value = e.message || '招聘需求创建失败'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="hcm-mask" @click.self="emit('close')">
    <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="新建招聘需求">
      <div class="hcm-modal-head">
        <div>
          <h3>新建招聘需求</h3>
          <p class="hcm-modal-sub hcm-muted">提交后进入「招聘中」，可在候选人管道中开始收简历与安排面试。</p>
        </div>
        <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>

      <div class="hcm-modal-body">
        <div class="hcm-form-grid">
          <label class="hcm-field">
            <span>招聘岗位 *</span>
            <input v-model="values.title" type="text" placeholder="如：高级前端工程师" :aria-invalid="Boolean(errors.title)" />
            <small v-if="errors.title" class="hcm-field-error">{{ errors.title }}</small>
          </label>
          <label class="hcm-field">
            <span>用人部门 *</span>
            <select v-model="values.departmentId" :aria-invalid="Boolean(errors.departmentId)">
              <option value="">请选择用人部门</option>
              <option v-for="item in departments" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
            <small v-if="errors.departmentId" class="hcm-field-error">{{ errors.departmentId }}</small>
          </label>
          <label class="hcm-field">
            <span>任职岗位</span>
            <select v-model="values.positionId">
              <option value="">沿用招聘岗位名称</option>
              <option v-for="item in positionOptions" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="hcm-field">
            <span>招聘人数 *</span>
            <input v-model.number="values.headcount" type="number" min="1" :aria-invalid="Boolean(errors.headcount)" />
            <small v-if="errors.headcount" class="hcm-field-error">{{ errors.headcount }}</small>
          </label>
          <label class="hcm-field">
            <span>优先级</span>
            <select v-model="values.priority">
              <option v-for="item in PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="hcm-field">
            <span>招聘渠道</span>
            <select v-model="values.channel">
              <option v-for="item in CHANNELS" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label class="hcm-field">
            <span>工作地点</span>
            <input v-model="values.location" type="text" placeholder="如：上海" />
          </label>
          <label class="hcm-field">
            <span>招聘负责人</span>
            <input v-model="values.owner" type="text" placeholder="如：徐婷" />
          </label>
          <label class="hcm-field">
            <span>目标完成日期 *</span>
            <input v-model="values.targetDate" type="date" :aria-invalid="Boolean(errors.targetDate)" />
            <small v-if="errors.targetDate" class="hcm-field-error">{{ errors.targetDate }}</small>
          </label>
          <label class="hcm-field">
            <span>薪酬范围</span>
            <input v-model="values.salaryRange" type="text" placeholder="如：25-40K · 14 薪" />
          </label>
        </div>

        <label class="hcm-field" style="margin-top: 12px;">
          <span>岗位职责</span>
          <textarea v-model="values.description" rows="3" placeholder="描述该岗位的核心职责与业务场景"></textarea>
        </label>
        <label class="hcm-field" style="margin-top: 12px;">
          <span>任职要求</span>
          <textarea v-model="values.requirements" rows="3" placeholder="描述经验、技能与能力要求"></textarea>
        </label>

        <p class="hcm-muted" style="margin-top: 10px; font-size: 12px;">
          候选人来源渠道包含：{{ CANDIDATE_SOURCES.join('、') }}
        </p>
        <p v-if="submitError" class="hcm-form-error">{{ submitError }}</p>
      </div>

      <div class="hcm-modal-foot">
        <button class="hcm-btn ghost" type="button" @click="emit('close')">取消</button>
        <button class="hcm-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '提交中…' : '创建招聘需求' }}
        </button>
      </div>
    </div>
  </div>
</template>
