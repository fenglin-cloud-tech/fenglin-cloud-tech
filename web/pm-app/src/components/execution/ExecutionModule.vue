<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import TaskBoardView from './TaskBoardView.vue'
import TimesheetView from './TimesheetView.vue'
import IssueRiskView from './IssueRiskView.vue'
import ChangeRequestView from './ChangeRequestView.vue'
import TaskFormDialog from '../project/TaskFormDialog.vue'
import { PM_PERMISSIONS } from '../../constants'
import { progressPercent, weekStartOf } from '../../format'

const props = defineProps({
  sub: { type: String, default: 'board' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true },
  projectOptions: { type: Array, default: () => [] },
  initialProjectId: { type: String, default: '' },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['select-project', 'sub-change'])

const { client, showToast } = inject('pm')

const activeProjectId = ref('')
const weekStart = ref(weekStartOf())
const tasks = reactive({ items: [], loading: false, error: '' })
const timesheets = reactive({ items: [], loading: false, error: '' })
const issues = reactive({ items: [], loading: false, error: '' })
const changes = reactive({ items: [], loading: false, error: '' })
const saving = reactive({ task: false, taskError: '', timesheet: false, issue: false, change: false })

const taskDialog = reactive({ open: false, task: null })

const canTaskWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.TASK_WRITE))
const canTimesheetWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.TIMESHEET_WRITE))
const canTimesheetApprove = computed(() => props.permissionSet.has(PM_PERMISSIONS.TIMESHEET_APPROVE))
const canChangeWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.PROJECT_WRITE))
const canChangeApprove = computed(() => props.permissionSet.has(PM_PERMISSIONS.PROJECT_APPROVE))
const activeProject = computed(() => props.projectOptions.find(item => item.id === activeProjectId.value) || null)

function ensureSelection() {
  if (activeProjectId.value) {
    return activeProjectId.value
  }
  const preferred = props.projectOptions.find(item => item.status === 'ACTIVE') || props.projectOptions[0]
  activeProjectId.value = props.initialProjectId || preferred?.id || ''
  return activeProjectId.value
}

function selectProject(id) {
  activeProjectId.value = id
  emit('select-project', id)
}

async function loadTasks() {
  if (!activeProjectId.value) {
    return
  }
  tasks.loading = true
  tasks.error = ''
  try {
    tasks.items = await client.value.tasks({ projectId: activeProjectId.value })
  } catch (error) {
    tasks.error = error.message
    tasks.items = []
  } finally {
    tasks.loading = false
  }
}

async function loadTimesheets() {
  if (!activeProjectId.value) {
    return
  }
  timesheets.loading = true
  timesheets.error = ''
  try {
    const start = weekStartOf(weekStart.value)
    const endDate = new Date(`${start}T00:00:00`)
    endDate.setDate(endDate.getDate() + 6)
    const to = `${endDate.getFullYear()}-${String(endDate.getMonth() + 1).padStart(2, '0')}-${String(endDate.getDate()).padStart(2, '0')}`
    const data = await client.value.timesheets({
      projectId: activeProjectId.value,
      from: start,
      to
    })
    timesheets.items = data.items || []
  } catch (error) {
    timesheets.error = error.message
    timesheets.items = []
  } finally {
    timesheets.loading = false
  }
}

async function loadIssues() {
  if (!activeProjectId.value) {
    return
  }
  issues.loading = true
  issues.error = ''
  try {
    issues.items = await client.value.issues(activeProjectId.value)
  } catch (error) {
    issues.error = error.message
    issues.items = []
  } finally {
    issues.loading = false
  }
}

async function loadChanges() {
  if (!activeProjectId.value) {
    return
  }
  changes.loading = true
  changes.error = ''
  try {
    changes.items = await client.value.changes(activeProjectId.value)
  } catch (error) {
    changes.error = error.message
    changes.items = []
  } finally {
    changes.loading = false
  }
}

async function loadSub() {
  ensureSelection()
  if (!activeProjectId.value) {
    return
  }
  if (props.sub === 'board') {
    await loadTasks()
  } else if (props.sub === 'timesheet') {
    await Promise.all([loadTasks(), loadTimesheets()])
  } else if (props.sub === 'issues') {
    await loadIssues()
  } else {
    await loadChanges()
  }
}

async function moveTask(task, status) {
  saving.task = true
  try {
    await client.value.updateTask(task.id, { status })
    showToast(`「${task.name}」已推进到${status === 'DONE' ? '已完成' : status === 'REVIEW' ? '待验收' : status === 'DOING' ? '进行中' : '待开始'}`)
    await loadTasks()
  } catch (error) {
    showToast(`任务推进失败：${error.message}`)
  } finally {
    saving.task = false
  }
}

async function progressTask(task, delta) {
  saving.task = true
  try {
    await client.value.updateTask(task.id, {
      progress: Math.min(100, progressPercent(task.progress) + delta) / 100
    })
    await loadTasks()
  } catch (error) {
    showToast(`进度更新失败：${error.message}`)
  } finally {
    saving.task = false
  }
}

function openTaskEdit(task) {
  taskDialog.open = true
  taskDialog.task = task
}

async function submitTaskEdit(body) {
  saving.task = true
  saving.taskError = ''
  try {
    await client.value.updateTask(taskDialog.task.id, body)
    showToast('任务已更新')
    taskDialog.open = false
    await loadTasks()
  } catch (error) {
    saving.taskError = error.message
  } finally {
    saving.task = false
  }
}

async function createTimesheet(body) {
  saving.timesheet = true
  try {
    await client.value.createTimesheet(body)
    showToast('工时已保存为草稿，可提交审批')
    await loadTimesheets()
  } catch (error) {
    showToast(`工时填报失败：${error.message}`)
  } finally {
    saving.timesheet = false
  }
}

async function submitTimesheet(entry) {
  saving.timesheet = true
  try {
    // 真实模式下明细行带 sheetId：提交与审批都指向周工时单
    await client.value.submitTimesheet(entry.sheetId || entry.id)
    showToast('工时已提交审批')
    await loadTimesheets()
  } catch (error) {
    showToast(`工时提交失败：${error.message}`)
  } finally {
    saving.timesheet = false
  }
}

async function decideTimesheet(entry, decision) {
  saving.timesheet = true
  try {
    await client.value.approveTimesheet(entry.sheetId || entry.id, { decision, comment: decision === 'REJECT' ? '工时说明不完整，请补充' : '' })
    showToast(decision === 'REJECT' ? '工时已驳回' : '工时已审批通过')
    await loadTimesheets()
  } catch (error) {
    showToast(`工时审批失败：${error.message}`)
  } finally {
    saving.timesheet = false
  }
}

async function createIssue(body) {
  saving.issue = true
  try {
    await client.value.createIssue(activeProjectId.value, body)
    showToast('问题与风险已登记')
    await loadIssues()
  } catch (error) {
    showToast(`登记失败：${error.message}`)
  } finally {
    saving.issue = false
  }
}

async function updateIssue(issue, status) {
  saving.issue = true
  try {
    await client.value.updateIssue(issue.id, { status })
    showToast(status === 'RESOLVED' ? '已标记为解决' : '状态已更新')
    await loadIssues()
  } catch (error) {
    showToast(`更新失败：${error.message}`)
  } finally {
    saving.issue = false
  }
}

async function createChange(body) {
  saving.change = true
  try {
    await client.value.createChange(activeProjectId.value, body)
    showToast('变更请求已提交审批')
    await loadChanges()
  } catch (error) {
    showToast(`变更提交失败：${error.message}`)
  } finally {
    saving.change = false
  }
}

async function approveChange(change, body) {
  saving.change = true
  try {
    await client.value.approveChange(change.id, body)
    showToast(body.decision === 'REJECT' ? '变更已驳回' : '变更已批准')
    await loadChanges()
  } catch (error) {
    showToast(`变更审批失败：${error.message}`)
  } finally {
    saving.change = false
  }
}

function changeWeek(offset) {
  const date = new Date(`${weekStartOf(weekStart.value)}T00:00:00`)
  date.setDate(date.getDate() + offset)
  weekStart.value = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

watch(() => props.sub, () => {
  loadSub()
})

watch(activeProjectId, () => {
  loadSub()
  emit('select-project', activeProjectId.value)
})

watch(weekStart, () => {
  if (props.sub === 'timesheet') {
    loadTimesheets()
  }
})

// 项目清单由外层异步加载，到货后自动选中首个项目并拉取当前页签数据
watch(() => props.projectOptions, list => {
  if (!activeProjectId.value && list.length) {
    loadSub()
  }
})

onMounted(loadSub)
</script>

<template>
  <section>
    <div class="pm-project-picker">
      <label class="pm-field">
        <span class="pm-field-label">当前项目</span>
        <select
          class="pm-select"
          :value="activeProjectId"
          aria-label="执行项目"
          @change="selectProject($event.target.value)"
        >
          <option v-for="item in projectOptions" :key="item.id" :value="item.id">
            {{ item.no }} · {{ item.name }}
          </option>
        </select>
      </label>
      <span v-if="activeProject" class="pm-muted" style="font-size: 11.5px;">
        {{ activeProject.manager }} · {{ activeProject.department }} · 进度 {{ activeProject.progress }}%
      </span>
    </div>

    <TaskBoardView
      v-if="sub === 'board'"
      :project="activeProject"
      :tasks="tasks.items"
      :loading="tasks.loading"
      :error="tasks.error"
      :can-write="canTaskWrite"
      :saving="saving.task"
      @retry="loadTasks"
      @move="moveTask"
      @progress="progressTask"
      @edit="openTaskEdit"
    />

    <TimesheetView
      v-else-if="sub === 'timesheet'"
      :entries="timesheets.items"
      :week-start="weekStart"
      :tasks="tasks.items"
      :project-id="activeProjectId"
      :project-name="activeProject?.name || ''"
      :user-name="userName"
      :loading="timesheets.loading || tasks.loading"
      :error="timesheets.error || tasks.error"
      :can-write="canTimesheetWrite"
      :can-approve="canTimesheetApprove"
      :submitting="saving.timesheet"
      :permission-set="permissionSet"
      @prev="changeWeek(-7)"
      @next="changeWeek(7)"
      @current="weekStart = weekStartOf()"
      @retry="loadTimesheets"
      @create="createTimesheet"
      @submit="submitTimesheet"
      @decide="decideTimesheet"
    />

    <IssueRiskView
      v-else-if="sub === 'issues'"
      :project="activeProject"
      :issues="issues.items"
      :owners="meta.taskOwners || []"
      :loading="issues.loading"
      :error="issues.error"
      :can-write="canTaskWrite"
      :saving="saving.issue"
      :permission-set="permissionSet"
      @retry="loadIssues"
      @create="createIssue"
      @update="updateIssue"
    />

    <ChangeRequestView
      v-else
      :project="activeProject"
      :changes="changes.items"
      :loading="changes.loading"
      :error="changes.error"
      :can-write="canChangeWrite"
      :can-approve="canChangeApprove"
      :saving="saving.change"
      :permission-set="permissionSet"
      @retry="loadChanges"
      @create="createChange"
      @approve="approveChange"
    />

    <TaskFormDialog
      v-if="taskDialog.open"
      :task="taskDialog.task"
      :owners="meta.taskOwners || []"
      :submitting="saving.task"
      :error="saving.taskError"
      @close="taskDialog.open = false"
      @submit="submitTaskEdit"
    />
  </section>
</template>
