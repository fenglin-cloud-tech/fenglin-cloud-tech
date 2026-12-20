<script setup>
import { computed, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import PermissionNote from '../PermissionNote.vue'
import TaskFormDialog from './TaskFormDialog.vue'
import { PM_PERMISSIONS } from '../../constants'
import { dateText, hours, progressPercent } from '../../format'
import { missingPermissionNotes } from '../../permissions'

const props = defineProps({
  project: { type: Object, default: null },
  tasks: { type: Array, default: () => [] },
  milestones: { type: Array, default: () => [] },
  owners: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  saving: { type: Boolean, default: false },
  saveError: { type: String, default: '' },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['retry', 'create', 'update'])

const collapsed = ref(new Set())
const dialog = ref({ open: false, task: null, parentId: '' })

const canWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.TASK_WRITE))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [PM_PERMISSIONS.TASK_WRITE]))

const depthOf = computed(() => {
  const map = new Map(props.tasks.map(item => [item.id, item]))
  const cache = new Map()
  function resolve(task) {
    if (!task.parentId) {
      return 0
    }
    if (cache.has(task.id)) {
      return cache.get(task.id)
    }
    let depth = 0
    let current = task
    const guard = new Set()
    while (current?.parentId && map.has(current.parentId) && !guard.has(current.id)) {
      guard.add(current.id)
      depth += 1
      current = map.get(current.parentId)
    }
    cache.set(task.id, depth)
    return depth
  }
  const result = {}
  props.tasks.forEach(task => {
    result[task.id] = resolve(task)
  })
  return result
})

const visibleTasks = computed(() => {
  const map = new Map(props.tasks.map(item => [item.id, item]))
  return props.tasks.filter(task => {
    let parentId = task.parentId
    const guard = new Set()
    while (parentId && map.has(parentId) && !guard.has(parentId)) {
      guard.add(parentId)
      if (collapsed.value.has(parentId)) {
        return false
      }
      parentId = map.get(parentId)?.parentId
    }
    return true
  })
})

function hasChildren(id) {
  return props.tasks.some(item => item.parentId === id)
}

function toggle(id) {
  const next = new Set(collapsed.value)
  if (next.has(id)) {
    next.delete(id)
  } else {
    next.add(id)
  }
  collapsed.value = next
}

function openCreate(parent = null) {
  dialog.value = { open: true, task: null, parentId: parent?.id || '' }
}

function openEdit(task) {
  dialog.value = { open: true, task, parentId: task.parentId }
}

function submit(body) {
  if (dialog.value.task) {
    emit('update', dialog.value.task.id, body)
  } else {
    emit('create', body)
  }
}

function closeDialog() {
  dialog.value = { open: false, task: null, parentId: '' }
}

function closeAfterSave() {
  closeDialog()
}

watch(() => props.saving, (value, oldValue) => {
  if (oldValue && !value && !props.saveError) {
    closeDialog()
  }
})

defineExpose({ closeAfterSave })
</script>

<template>
  <section>
    <StatusState v-if="loading" state="loading" title="正在加载 WBS 与任务树…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="WBS 加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <template v-else-if="project">
      <PermissionNote
        :notes="permissionNotes"
        title="任务维护入口已按权限收起"
        description="当前角色可查看 WBS，以下操作已隐藏或禁用："
      />

      <div class="pm-card">
        <div class="pm-card-head">
          <div>
            <h4>{{ project.name }} · WBS 与任务树</h4>
            <span class="pm-muted">{{ tasks.length }} 个任务节点 · 预估 {{ hours(tasks.reduce((total, item) => total + Number(item.estimateHours || 0), 0)) }}</span>
          </div>
          <button v-if="canWrite" class="pm-btn small copper" type="button" @click="openCreate()">
            + 新增任务
          </button>
        </div>

        <div class="pm-wbs">
          <div class="pm-wbs-head">
            <span>WBS / 任务</span>
            <span>负责人</span>
            <span>状态</span>
            <span>进度</span>
            <span>计划周期</span>
            <span>操作</span>
          </div>
          <div
            v-for="task in visibleTasks"
            :key="task.id"
            class="pm-wbs-row"
            :class="{ 'is-done': task.status === 'DONE' }"
          >
            <div class="pm-wbs-name" :style="`padding-left: ${depthOf[task.id] * 18}px`">
              <button
                v-if="hasChildren(task.id)"
                class="pm-tree-toggle"
                type="button"
                :aria-label="collapsed.has(task.id) ? '展开子任务' : '收起子任务'"
                @click="toggle(task.id)"
              >
                {{ collapsed.has(task.id) ? '▸' : '▾' }}
              </button>
              <span v-else class="pm-tree-dot" aria-hidden="true"></span>
              <span class="pm-cell-no">{{ task.wbs }}</span>
              <strong>{{ task.name }}</strong>
              <span v-if="task.dependsOnText" class="pm-cell-sub">依赖：{{ task.dependsOnText }}</span>
            </div>
            <span class="pm-cell-main">{{ task.owner || '—' }}</span>
            <span><StatusBadge kind="task" :value="task.status" /></span>
            <span class="pm-wbs-progress">
              <span class="pm-progress"><span :style="`width: ${progressPercent(task.progress)}%`"></span></span>
              <span class="pm-cell-sub">{{ progressPercent(task.progress) }}%</span>
            </span>
            <span class="pm-cell-sub">{{ dateText(task.startDate) }} ~ {{ dateText(task.endDate) }}</span>
            <span class="pm-actions">
              <button v-if="canWrite" class="pm-link-btn" type="button" @click="openEdit(task)">编辑</button>
              <button v-if="canWrite" class="pm-link-btn" type="button" @click="openCreate(task)">子任务</button>
              <span v-if="!canWrite" class="pm-muted">只读</span>
            </span>
          </div>
          <p v-if="!tasks.length" class="pm-muted" style="padding: 16px;">暂无任务，先拆解 WBS 并设置里程碑。</p>
        </div>
      </div>

      <TaskFormDialog
        v-if="dialog.open"
        :task="dialog.task"
        :parent-id="dialog.parentId"
        :owners="owners"
        :milestones="milestones"
        :submitting="saving"
        :error="saveError"
        @close="closeDialog"
        @submit="submit"
      />
    </template>
  </section>
</template>
