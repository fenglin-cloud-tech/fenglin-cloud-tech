<script setup>
import { reactive, watch } from 'vue'
import { PRIORITIES, TASK_STATUSES } from '../../constants'
import { progressPercent } from '../../format'

const props = defineProps({
  task: { type: Object, default: null },
  parentId: { type: String, default: '' },
  owners: { type: Array, default: () => [] },
  milestones: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: '',
  owner: '',
  status: 'TODO',
  priority: 'MEDIUM',
  startDate: '',
  endDate: '',
  estimateHours: 0,
  actualHours: 0,
  progress: 0,
  milestoneId: ''
})

watch(() => props.task, task => {
  if (task) {
    Object.assign(form, {
      name: task.name || '',
      owner: task.owner || '',
      status: task.status || 'TODO',
      priority: task.priority || 'MEDIUM',
      startDate: task.startDate || '',
      endDate: task.endDate || '',
      estimateHours: Number(task.estimateHours || 0),
      actualHours: Number(task.actualHours || 0),
      progress: progressPercent(task.progress),
      milestoneId: task.milestoneId || ''
    })
  }
}, { immediate: true })

function submit() {
  emit('submit', {
    ...form,
    parentId: props.task?.parentId || props.parentId,
    estimateHours: Number(form.estimateHours || 0),
    actualHours: Number(form.actualHours || 0),
    progress: Number(form.progress || 0) / 100
  })
}
</script>

<template>
  <div class="pm-modal-mask" role="presentation" @click.self="emit('close')">
    <div class="pm-modal" role="dialog" aria-modal="true">
      <header class="pm-modal-head">
        <h2>{{ task ? '编辑任务' : '新增任务' }}</h2>
        <p class="pm-muted">{{ task ? `${task.wbs} · ${task.name}` : '任务将加入当前项目 WBS 结构' }}</p>
      </header>
      <div class="pm-modal-body">
        <div class="pm-form-grid">
          <label class="pm-field is-span-2">
            <span class="pm-field-label">任务名称 *</span>
            <input v-model="form.name" class="pm-input" aria-label="任务名称" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">负责人</span>
            <select v-model="form.owner" class="pm-select" aria-label="任务负责人">
              <option value="">未指定</option>
              <option v-for="item in owners" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label class="pm-field">
            <span class="pm-field-label">状态</span>
            <select v-model="form.status" class="pm-select" aria-label="任务状态">
              <option v-for="item in TASK_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="pm-field">
            <span class="pm-field-label">优先级</span>
            <select v-model="form.priority" class="pm-select" aria-label="任务优先级">
              <option v-for="item in PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="pm-field">
            <span class="pm-field-label">关联里程碑</span>
            <select v-model="form.milestoneId" class="pm-select" aria-label="关联里程碑">
              <option value="">不关联</option>
              <option v-for="item in milestones" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="pm-field">
            <span class="pm-field-label">开始日期</span>
            <input v-model="form.startDate" class="pm-input" type="date" aria-label="任务开始日期" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">结束日期</span>
            <input v-model="form.endDate" class="pm-input" type="date" aria-label="任务结束日期" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">预估工时（小时）</span>
            <input v-model.number="form.estimateHours" class="pm-input" type="number" min="0" aria-label="预估工时" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">实际工时（小时）</span>
            <input v-model.number="form.actualHours" class="pm-input" type="number" min="0" aria-label="实际工时" />
          </label>
          <label class="pm-field is-span-2">
            <span class="pm-field-label">完成进度（%）</span>
            <input v-model.number="form.progress" class="pm-input" type="range" min="0" max="100" step="5" aria-label="任务进度" />
            <span class="pm-muted" style="font-size: 11px;">{{ form.progress }}%</span>
          </label>
        </div>
        <p v-if="error" class="pm-error">{{ error }}</p>
      </div>
      <footer class="pm-modal-foot">
        <button class="pm-btn" type="button" @click="emit('close')">取消</button>
        <button class="pm-btn primary" type="button" :disabled="submitting" @click="submit">
          {{ submitting ? '保存中…' : '保存任务' }}
        </button>
      </footer>
    </div>
  </div>
</template>
