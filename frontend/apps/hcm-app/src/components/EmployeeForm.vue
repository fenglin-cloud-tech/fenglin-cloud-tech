<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from './StatusBadge.vue'
import {
  CONTRACT_TYPES,
  EMPLOYMENT_TYPES,
  FORM_MODES,
  GENDERS,
  OFFBOARD_TYPES,
  REGULARIZE_RESULTS
} from '../constants'
import { defaultEmployeeNo } from '../backend'

const props = defineProps({
  mode: { type: String, required: true },
  employee: { type: Object, default: null },
  departments: { type: Array, default: () => [] },
  positions: { type: Array, default: () => [] },
  options: { type: Object, default: () => ({}) },
  prefill: { type: Object, default: null },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted', 'view'])

const today = new Date().toISOString().slice(0, 10)

const meta = computed(() => FORM_MODES[props.mode] || FORM_MODES.onboard)

const values = reactive({
  employeeNo: props.mode === 'onboard' ? defaultEmployeeNo() : '',
  name: '',
  gender: '男',
  phone: '',
  email: '',
  departmentId: '',
  positionId: '',
  hireDate: today,
  employmentType: '全职',
  managerName: '',
  workLocation: '',
  contractType: '固定期限',
  contractEnd: '',
  effectiveDate: today,
  result: '通过',
  comment: '',
  toDepartmentId: '',
  toPositionId: '',
  level: '',
  reason: '',
  leaveDate: today,
  type: '主动离职',
  handoverTo: '',
  confirmed: false
})

if (props.mode === 'regularize') {
  values.effectiveDate = props.employee?.regularDate || today
}
if (props.mode === 'transfer') {
  values.toDepartmentId = props.employee?.departmentId || ''
  values.managerName = props.employee?.managerName || ''
  values.level = props.employee?.level || ''
}
if (props.mode === 'offboard') {
  values.leaveDate = today
}
// 招聘转员工：带入候选人姓名、联系方式与应聘部门/岗位，工号与入职日期仍由 HR 确认
if (props.mode === 'onboard' && props.prefill) {
  ;['name', 'gender', 'phone', 'email', 'departmentId', 'positionId', 'employmentType', 'workLocation']
    .forEach(key => {
      if (props.prefill[key]) {
        values[key] = props.prefill[key]
      }
    })
}

const step = ref('edit')
const errors = reactive({})
const submitting = ref(false)
const submitError = ref('')
const result = ref(null)
const createdEmployee = ref(null)

const contractTypes = computed(() => props.options.contractTypes || CONTRACT_TYPES)
const employmentTypes = computed(() => props.options.employmentTypes || EMPLOYMENT_TYPES)
const genders = computed(() => props.options.genders || GENDERS)
const regularizeResults = computed(() => props.options.regularizeResults || REGULARIZE_RESULTS)
const offboardTypes = computed(() => props.options.offboardTypes || OFFBOARD_TYPES)

const positionsForDepartment = computed(() =>
  props.positions.filter(item =>
    !values.departmentId || !item.departmentId || item.departmentId === values.departmentId
  )
)
const transferPositions = computed(() =>
  props.positions.filter(item => !item.departmentId || item.departmentId === values.toDepartmentId)
)

const currentDepartmentName = computed(() => {
  const id = props.employee?.departmentId
  return props.employee?.departmentName || (id ? departmentName(id) : '')
})

function clearErrors() {
  Object.keys(errors).forEach(key => {
    delete errors[key]
  })
}

function validate() {
  clearErrors()
  if (props.mode === 'onboard') {
    if (!values.employeeNo.trim()) {
      errors.employeeNo = '请输入工号'
    }
    if (!values.name.trim()) {
      errors.name = '请输入员工姓名'
    }
    if (!/^1[3-9]\d{9}$/.test(values.phone)) {
      errors.phone = '请输入 11 位有效手机号'
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(values.email)) {
      errors.email = '请输入有效邮箱地址'
    }
    if (!values.departmentId) {
      errors.departmentId = '请选择所属部门'
    }
    if (!values.positionId) {
      errors.positionId = '请选择任职岗位'
    }
    if (!values.hireDate) {
      errors.hireDate = '请选择入职日期'
    }
  }
  if (props.mode === 'regularize') {
    if (!values.effectiveDate) {
      errors.effectiveDate = '请选择转正生效日期'
    }
    if (values.comment.trim().length < 4) {
      errors.comment = '请填写不少于 4 个字的转正意见'
    }
  }
  if (props.mode === 'transfer') {
    if (!values.toDepartmentId) {
      errors.toDepartmentId = '请选择调入部门'
    }
    if (!values.toPositionId) {
      errors.toPositionId = '请选择调岗后岗位'
    }
    if (!values.effectiveDate) {
      errors.effectiveDate = '请选择调岗生效日期'
    }
    if (values.reason.trim().length < 4) {
      errors.reason = '请填写不少于 4 个字的调岗原因'
    }
  }
  if (props.mode === 'offboard') {
    if (!values.leaveDate) {
      errors.leaveDate = '请选择离职日期'
    }
    if (!values.handoverTo.trim()) {
      errors.handoverTo = '请填写工作交接人'
    }
    if (values.reason.trim().length < 4) {
      errors.reason = '请填写不少于 4 个字的离职原因'
    }
    if (!values.confirmed) {
      errors.confirmed = '请确认已完成工作交接与资产归还'
    }
  }
  return Object.keys(errors).length === 0
}

function next() {
  if (validate()) {
    step.value = 'confirm'
  }
}

function back() {
  step.value = 'edit'
}

function departmentName(id) {
  return props.departments.find(item => item.id === id)?.name || id || '—'
}

function positionName(id) {
  return props.positions.find(item => item.id === id)?.name || id || '—'
}

const summary = computed(() => {
  if (props.mode === 'onboard') {
    return [
      { label: '工号', value: values.employeeNo },
      { label: '姓名', value: values.name },
      { label: '手机号', value: values.phone },
      { label: '邮箱', value: values.email },
      { label: '所属部门', value: departmentName(values.departmentId) },
      { label: '任职岗位', value: positionName(values.positionId) },
      { label: '入职日期', value: values.hireDate },
      { label: '用工类型', value: values.employmentType },
      { label: '合同类型', value: values.contractType }
    ]
  }
  if (props.mode === 'regularize') {
    return [
      { label: '员工', value: `${props.employee?.name || ''}（${props.employee?.employeeNo || ''}）` },
      { label: '转正结果', value: values.result },
      { label: '生效日期', value: values.effectiveDate },
      { label: '转正意见', value: values.comment }
    ]
  }
  if (props.mode === 'transfer') {
    return [
      { label: '员工', value: `${props.employee?.name || ''}（${props.employee?.employeeNo || ''}）` },
      { label: '原部门 / 岗位', value: `${currentDepartmentName.value} / ${props.employee?.positionName || ''}` },
      { label: '调入部门', value: departmentName(values.toDepartmentId) },
      { label: '调岗后岗位', value: positionName(values.toPositionId) },
      { label: '生效日期', value: values.effectiveDate },
      { label: '直属上级', value: values.managerName || props.employee?.managerName || '—' },
      { label: '调岗原因', value: values.reason }
    ]
  }
  return [
    { label: '员工', value: `${props.employee?.name || ''}（${props.employee?.employeeNo || ''}）` },
    { label: '离职类型', value: values.type },
    { label: '离职日期', value: values.leaveDate },
    { label: '工作交接人', value: values.handoverTo },
    { label: '离职原因', value: values.reason }
  ]
})

function buildPayload() {
  if (props.mode === 'onboard') {
    return {
      employeeNo: values.employeeNo.trim(),
      name: values.name.trim(),
      gender: values.gender,
      phone: values.phone,
      email: values.email.trim(),
      departmentId: values.departmentId,
      positionId: values.positionId,
      hireDate: values.hireDate,
      employmentType: values.employmentType,
      managerName: values.managerName.trim(),
      workLocation: values.workLocation.trim(),
      contractType: values.contractType,
      contractEnd: values.contractEnd
    }
  }
  if (props.mode === 'regularize') {
    return {
      effectiveDate: values.effectiveDate,
      result: values.result,
      comment: values.comment.trim()
    }
  }
  if (props.mode === 'transfer') {
    return {
      toDepartmentId: values.toDepartmentId,
      toPositionId: values.toPositionId,
      effectiveDate: values.effectiveDate,
      managerName: values.managerName.trim(),
      level: values.level.trim(),
      reason: values.reason.trim()
    }
  }
  return {
    leaveDate: values.leaveDate,
    type: values.type,
    handoverTo: values.handoverTo.trim(),
    reason: values.reason.trim()
  }
}

async function submit() {
  if (submitting.value) {
    return
  }
  submitting.value = true
  submitError.value = ''
  try {
    const response = await props.submitHandler(buildPayload())
    result.value = response
    createdEmployee.value = response?.employee || response || null
    step.value = 'success'
    emit('submitted', response)
  } catch (e) {
    submitError.value = e.message || '提交失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

function restart() {
  clearErrors()
  submitError.value = ''
  result.value = null
  step.value = 'edit'
  values.employeeNo = defaultEmployeeNo()
  values.name = ''
  values.phone = ''
  values.email = ''
  values.departmentId = ''
  values.positionId = ''
  values.hireDate = today
}

function viewEmployee() {
  emit('view', createdEmployee.value)
  emit('close')
}

function onDepartmentChange() {
  values.positionId = ''
}
</script>

<template>
  <div class="hcm-mask" @click.self="emit('close')">
    <div class="hcm-modal hcm-form-modal" role="dialog" aria-modal="true" :aria-label="meta.title">
      <div class="hcm-modal-head">
        <div>
          <h3>{{ meta.title }}</h3>
          <p v-if="employee && mode !== 'onboard'" class="hcm-muted hcm-modal-sub">
            {{ employee.name }} · {{ employee.employeeNo }} · {{ employee.positionName }}
            <StatusBadge :status="employee.status" />
          </p>
        </div>
        <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>

      <div v-if="step === 'success'" class="hcm-modal-body">
        <div class="hcm-success" role="status">
          <div class="hcm-success-icon" aria-hidden="true">✓</div>
          <h4>{{ meta.successTitle }}</h4>
          <p class="hcm-muted">
            {{ createdEmployee?.name || employee?.name }}（{{ createdEmployee?.employeeNo || employee?.employeeNo }}）
            已写入组织人事档案，相关待办与通知已同步到统一工作台。
          </p>
          <p v-if="mode === 'onboard'" class="hcm-muted">
            入职日期 {{ values.hireDate }}，状态为「待入职」，请提醒新同事按指引完成账号激活。
          </p>
          <p v-else-if="mode === 'offboard'" class="hcm-muted">
            离职日期 {{ values.leaveDate }}，账号与权限将在当天停用。
          </p>
          <p v-else class="hcm-muted">生效日期 {{ values.effectiveDate }}，变更记录已写入员工时间线。</p>
        </div>
      </div>

      <div v-else-if="step === 'confirm'" class="hcm-modal-body">
        <div class="hcm-confirm">
          <p class="hcm-confirm-tip">请确认以下信息，提交后将写入组织人事档案并触发审批与通知。</p>
          <dl class="hcm-kv hcm-confirm-kv">
            <template v-for="item in summary" :key="item.label">
              <dt>{{ item.label }}</dt>
              <dd>{{ item.value || '—' }}</dd>
            </template>
          </dl>
          <p v-if="submitError" class="hcm-form-error" role="alert">{{ submitError }}</p>
        </div>
      </div>

      <div v-else class="hcm-modal-body">
        <template v-if="mode === 'onboard'">
          <div class="hcm-form-grid">
            <label class="hcm-field">
              <span>工号 *</span>
              <input
                v-model="values.employeeNo"
                placeholder="如：FL2026001"
                :aria-invalid="Boolean(errors.employeeNo)"
              />
              <small v-if="errors.employeeNo" class="hcm-field-error">{{ errors.employeeNo }}</small>
            </label>
            <label class="hcm-field">
              <span>姓名 *</span>
              <input v-model="values.name" placeholder="请输入员工姓名" :aria-invalid="Boolean(errors.name)" />
              <small v-if="errors.name" class="hcm-field-error">{{ errors.name }}</small>
            </label>
            <label class="hcm-field">
              <span>性别</span>
              <select v-model="values.gender">
                <option v-for="item in genders" :key="item" :value="item">{{ item }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>手机号 *</span>
              <input v-model="values.phone" placeholder="11 位手机号" :aria-invalid="Boolean(errors.phone)" />
              <small v-if="errors.phone" class="hcm-field-error">{{ errors.phone }}</small>
            </label>
            <label class="hcm-field">
              <span>邮箱 *</span>
              <input v-model="values.email" placeholder="name@fenglin.demo" :aria-invalid="Boolean(errors.email)" />
              <small v-if="errors.email" class="hcm-field-error">{{ errors.email }}</small>
            </label>
            <label class="hcm-field">
              <span>所属部门 *</span>
              <select v-model="values.departmentId" :aria-invalid="Boolean(errors.departmentId)" @change="onDepartmentChange">
                <option value="">请选择部门</option>
                <option v-for="item in departments" :key="item.id" :value="item.id">
                  {{ '　'.repeat(item.depth || 0) }}{{ item.name }}
                </option>
              </select>
              <small v-if="errors.departmentId" class="hcm-field-error">{{ errors.departmentId }}</small>
            </label>
            <label class="hcm-field">
              <span>任职岗位 *</span>
              <select v-model="values.positionId" :aria-invalid="Boolean(errors.positionId)">
                <option value="">请选择岗位</option>
                <option v-for="item in positionsForDepartment" :key="item.id" :value="item.id">
                  {{ item.name }}（{{ item.level }}）
                </option>
              </select>
              <small v-if="errors.positionId" class="hcm-field-error">{{ errors.positionId }}</small>
            </label>
            <label class="hcm-field">
              <span>入职日期 *</span>
              <input v-model="values.hireDate" type="date" :aria-invalid="Boolean(errors.hireDate)" />
              <small v-if="errors.hireDate" class="hcm-field-error">{{ errors.hireDate }}</small>
            </label>
            <label class="hcm-field">
              <span>用工类型</span>
              <select v-model="values.employmentType">
                <option v-for="item in employmentTypes" :key="item" :value="item">{{ item }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>直属上级</span>
              <input v-model="values.managerName" placeholder="默认取部门负责人" />
            </label>
            <label class="hcm-field">
              <span>合同类型</span>
              <select v-model="values.contractType">
                <option v-for="item in contractTypes" :key="item" :value="item">{{ item }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>合同到期日</span>
              <input v-model="values.contractEnd" type="date" />
            </label>
            <label class="hcm-field">
              <span>工作地点</span>
              <input v-model="values.workLocation" placeholder="默认取部门所在地" />
            </label>
          </div>
        </template>

        <template v-else-if="mode === 'regularize'">
          <div class="hcm-form-grid">
            <label class="hcm-field">
              <span>转正生效日期 *</span>
              <input v-model="values.effectiveDate" type="date" :aria-invalid="Boolean(errors.effectiveDate)" />
              <small v-if="errors.effectiveDate" class="hcm-field-error">{{ errors.effectiveDate }}</small>
            </label>
            <label class="hcm-field">
              <span>转正结果</span>
              <select v-model="values.result">
                <option v-for="item in regularizeResults" :key="item" :value="item">{{ item }}</option>
              </select>
            </label>
          </div>
          <label class="hcm-field">
            <span>转正意见 *</span>
            <textarea
              v-model="values.comment"
              rows="4"
              placeholder="填写试用期考核结论与后续目标"
              :aria-invalid="Boolean(errors.comment)"
            ></textarea>
            <small v-if="errors.comment" class="hcm-field-error">{{ errors.comment }}</small>
          </label>
        </template>

        <template v-else-if="mode === 'transfer'">
          <div class="hcm-form-grid">
            <label class="hcm-field">
              <span>调入部门 *</span>
              <select v-model="values.toDepartmentId" :aria-invalid="Boolean(errors.toDepartmentId)">
                <option value="">请选择调入部门</option>
                <option v-for="item in departments" :key="item.id" :value="item.id">
                  {{ '　'.repeat(item.depth || 0) }}{{ item.name }}
                </option>
              </select>
              <small v-if="errors.toDepartmentId" class="hcm-field-error">{{ errors.toDepartmentId }}</small>
            </label>
            <label class="hcm-field">
              <span>调岗后岗位 *</span>
              <select v-model="values.toPositionId" :aria-invalid="Boolean(errors.toPositionId)">
                <option value="">请选择岗位</option>
                <option v-for="item in transferPositions" :key="item.id" :value="item.id">
                  {{ item.name }}（{{ item.level }}）
                </option>
              </select>
              <small v-if="errors.toPositionId" class="hcm-field-error">{{ errors.toPositionId }}</small>
            </label>
            <label class="hcm-field">
              <span>生效日期 *</span>
              <input v-model="values.effectiveDate" type="date" :aria-invalid="Boolean(errors.effectiveDate)" />
              <small v-if="errors.effectiveDate" class="hcm-field-error">{{ errors.effectiveDate }}</small>
            </label>
            <label class="hcm-field">
              <span>直属上级</span>
              <input v-model="values.managerName" placeholder="调岗后直属上级" />
            </label>
            <label class="hcm-field">
              <span>职级</span>
              <input v-model="values.level" placeholder="如：P7" />
            </label>
          </div>
          <label class="hcm-field">
            <span>调岗原因 *</span>
            <textarea
              v-model="values.reason"
              rows="3"
              placeholder="填写调岗背景、业务需要或个人发展"
              :aria-invalid="Boolean(errors.reason)"
            ></textarea>
            <small v-if="errors.reason" class="hcm-field-error">{{ errors.reason }}</small>
          </label>
        </template>

        <template v-else>
          <div class="hcm-warning">
            离职办理将停用该员工账号与全部应用权限，并终止在履行中的合同，请确认交接已完成。
          </div>
          <div class="hcm-form-grid">
            <label class="hcm-field">
              <span>离职日期 *</span>
              <input v-model="values.leaveDate" type="date" :aria-invalid="Boolean(errors.leaveDate)" />
              <small v-if="errors.leaveDate" class="hcm-field-error">{{ errors.leaveDate }}</small>
            </label>
            <label class="hcm-field">
              <span>离职类型</span>
              <select v-model="values.type">
                <option v-for="item in offboardTypes" :key="item" :value="item">{{ item }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>工作交接人 *</span>
              <input v-model="values.handoverTo" placeholder="姓名" :aria-invalid="Boolean(errors.handoverTo)" />
              <small v-if="errors.handoverTo" class="hcm-field-error">{{ errors.handoverTo }}</small>
            </label>
          </div>
          <label class="hcm-field">
            <span>离职原因 *</span>
            <textarea
              v-model="values.reason"
              rows="3"
              placeholder="填写离职原因"
              :aria-invalid="Boolean(errors.reason)"
            ></textarea>
            <small v-if="errors.reason" class="hcm-field-error">{{ errors.reason }}</small>
          </label>
          <label class="hcm-checkbox">
            <input v-model="values.confirmed" type="checkbox" />
            <span>我确认已完成工作交接与资产归还</span>
          </label>
          <small v-if="errors.confirmed" class="hcm-field-error">{{ errors.confirmed }}</small>
        </template>
      </div>

      <div class="hcm-modal-foot">
        <template v-if="step === 'success'">
          <button v-if="mode === 'onboard'" class="hcm-btn" type="button" @click="restart">再办理一人</button>
          <button class="hcm-btn" type="button" @click="viewEmployee">查看员工档案</button>
          <button class="hcm-btn primary" type="button" @click="emit('close')">完成</button>
        </template>
        <template v-else-if="step === 'confirm'">
          <button class="hcm-btn" type="button" @click="back">返回修改</button>
          <button class="hcm-btn primary" type="button" :disabled="submitting" @click="submit">
            {{ submitting ? '提交中…' : '确认提交' }}
          </button>
        </template>
        <template v-else>
          <button class="hcm-btn" type="button" @click="emit('close')">取消</button>
          <button class="hcm-btn primary" type="button" @click="next">下一步</button>
        </template>
      </div>
    </div>
  </div>
</template>
