<script setup>
import { computed, reactive, watch } from 'vue'
import { PROJECT_MANAGERS, PROJECT_TYPES, PRIORITIES, DEPARTMENTS } from '../../constants'
import { today, addDays } from '../../format'

const props = defineProps({
  project: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: '',
  code: '',
  type: 'IMPLEMENTATION',
  customer: '',
  manager: '林清',
  department: '交付中心',
  priority: 'MEDIUM',
  startDate: today(),
  endDate: addDays(today(), 120),
  contractAmount: 0,
  budgetAmount: 0,
  // 工时审批按项目默认小时费率归集人工成本
  defaultHourlyRate: 200,
  description: '',
  objective: '',
  scope: ''
})

const isEdit = computed(() => Boolean(props.project))

watch(() => props.project, project => {
  if (!project) {
    return
  }
  Object.assign(form, {
    name: project.name || '',
    code: project.code || '',
    type: project.type || 'IMPLEMENTATION',
    customer: project.customer || '',
    manager: project.manager || '林清',
    department: project.department || '交付中心',
    priority: project.priority || 'MEDIUM',
    startDate: project.startDate || today(),
    endDate: project.endDate || addDays(today(), 120),
    contractAmount: Number(project.contractAmount || 0),
    budgetAmount: Number(project.budgetAmount || 0),
    defaultHourlyRate: Number(project.defaultHourlyRate || 0),
    description: project.description || '',
    objective: project.objective || '',
    scope: project.scope || ''
  })
}, { immediate: true })

function submit() {
  emit('submit', { ...form })
}
</script>

<template>
  <div class="pm-modal-mask" role="presentation" @click.self="emit('close')">
    <div class="pm-modal is-wide" role="dialog" aria-modal="true">
      <header class="pm-modal-head">
        <h2>{{ isEdit ? '编辑项目' : '新建项目' }}</h2>
        <p class="pm-muted">{{ isEdit ? '保存后更新项目基本信息，范围与预算变更请走变更请求。' : '保存后状态为草稿，确认范围与预算后提交立项审批。' }}</p>
      </header>
      <div class="pm-modal-body">
        <div class="pm-form-grid">
          <label class="pm-field is-span-2">
            <span class="pm-field-label">项目名称 *</span>
            <input v-model="form.name" class="pm-input" placeholder="如：华东智造 · 数字化中枢实施" aria-label="项目名称" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">项目编码</span>
            <input v-model="form.code" class="pm-input" placeholder="如：HD-IMS-HUB" aria-label="项目编码" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">项目类型</span>
            <select v-model="form.type" class="pm-select" aria-label="项目类型">
              <option v-for="item in PROJECT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="pm-field is-span-2">
            <span class="pm-field-label">客户 / 委托方</span>
            <input v-model="form.customer" class="pm-input" placeholder="内部项目可填写内部研发" aria-label="客户" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">项目经理</span>
            <select v-model="form.manager" class="pm-select" aria-label="项目经理">
              <option v-for="item in PROJECT_MANAGERS" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label class="pm-field">
            <span class="pm-field-label">所属部门</span>
            <select v-model="form.department" class="pm-select" aria-label="所属部门">
              <option v-for="item in DEPARTMENTS" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label class="pm-field">
            <span class="pm-field-label">优先级</span>
            <select v-model="form.priority" class="pm-select" aria-label="优先级">
              <option v-for="item in PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="pm-field">
            <span class="pm-field-label">计划开始</span>
            <input v-model="form.startDate" class="pm-input" type="date" aria-label="计划开始" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">计划结束</span>
            <input v-model="form.endDate" class="pm-input" type="date" aria-label="计划结束" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">合同金额（元）</span>
            <input v-model.number="form.contractAmount" class="pm-input" type="number" min="0" aria-label="合同金额" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">预算总额（元）</span>
            <input v-model.number="form.budgetAmount" class="pm-input" type="number" min="0" aria-label="预算总额" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">默认小时费率（元/小时）</span>
            <input v-model.number="form.defaultHourlyRate" class="pm-input" type="number" min="0" aria-label="默认小时费率" />
          </label>
          <label class="pm-field is-span-2">
            <span class="pm-field-label">项目背景</span>
            <textarea v-model="form.description" class="pm-textarea" rows="2" aria-label="项目背景"></textarea>
          </label>
          <label class="pm-field is-span-2">
            <span class="pm-field-label">项目目标</span>
            <textarea v-model="form.objective" class="pm-textarea" rows="2" aria-label="项目目标"></textarea>
          </label>
          <label class="pm-field is-span-2">
            <span class="pm-field-label">范围说明</span>
            <textarea v-model="form.scope" class="pm-textarea" rows="2" aria-label="范围说明"></textarea>
          </label>
        </div>
        <p v-if="error" class="pm-error">{{ error }}</p>
      </div>
      <footer class="pm-modal-foot">
        <button class="pm-btn" type="button" @click="emit('close')">取消</button>
        <button class="pm-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '保存中…' : '保存草稿' }}
        </button>
      </footer>
    </div>
  </div>
</template>
