<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import ProjectListView from './ProjectListView.vue'
import ProjectDetail from './ProjectDetail.vue'
import ProjectFormDialog from './ProjectFormDialog.vue'
import CharterView from './CharterView.vue'
import WbsView from './WbsView.vue'
import ScheduleView from './ScheduleView.vue'
import BaselineView from './BaselineView.vue'
import DrawerShell from '../DrawerShell.vue'
import ApprovalDialog from '../ApprovalDialog.vue'
import { PM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, projectActionStates } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'list' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true },
  projectOptions: { type: Array, default: () => [] },
  initialProjectId: { type: String, default: '' },
  autoOpenDetail: { type: Boolean, default: false }
})

const emit = defineEmits(['sub-change', 'select-project', 'projects-changed'])

const { client, showToast } = inject('pm')

const filters = reactive({ keyword: '', status: 'ALL', type: 'ALL', manager: 'ALL' })
const page = ref(1)
const size = ref(10)

const list = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const bundle = reactive({ project: null, loading: false, error: '' })
const charter = reactive({ data: null, loading: false, error: '', saving: false, saveError: '' })
const saving = reactive({ task: false, taskError: '', milestone: false, baseline: false, budget: false, resource: false, error: '' })

const detail = reactive({ open: false })
const approvalTarget = ref(null)
const approval = reactive({ submitting: false, error: '' })
const formState = reactive({ open: false, project: null, submitting: false, error: '' })

const activeProjectId = ref('')

const canWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.PROJECT_WRITE))
const canApprove = computed(() => props.permissionSet.has(PM_PERMISSIONS.PROJECT_APPROVE))
const canBaseline = computed(() => props.permissionSet.has(PM_PERMISSIONS.PROJECT_BASELINE))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  PM_PERMISSIONS.PROJECT_WRITE,
  PM_PERMISSIONS.PROJECT_APPROVE
]))
const activeProject = computed(() => bundle.project
  || props.projectOptions.find(item => item.id === activeProjectId.value)
  || null)
const actionStates = computed(() => projectActionStates(activeProject.value, { permissionSet: props.permissionSet }))

async function loadList() {
  list.loading = true
  list.error = ''
  try {
    const data = await client.value.projects({ ...filters, page: page.value, size: size.value })
    list.items = data.items || []
    list.total = data.total || 0
    list.summary = data.summary || null
  } catch (error) {
    list.error = error.message
    list.items = []
  } finally {
    list.loading = false
  }
}

async function loadBundle(projectId) {
  if (!projectId) {
    return
  }
  bundle.loading = true
  bundle.error = ''
  try {
    bundle.project = await client.value.project(projectId)
  } catch (error) {
    bundle.error = error.message
  } finally {
    bundle.loading = false
  }
}

async function loadCharter(projectId) {
  if (!projectId) {
    return
  }
  charter.loading = true
  charter.error = ''
  try {
    charter.data = await client.value.charter(projectId)
  } catch (error) {
    charter.error = error.message
  } finally {
    charter.loading = false
  }
}

function ensureSelection() {
  if (activeProjectId.value && props.projectOptions.some(item => item.id === activeProjectId.value)) {
    return activeProjectId.value
  }
  const preferred = props.projectOptions.find(item => item.status === 'ACTIVE')
    || props.projectOptions[0]
  activeProjectId.value = props.initialProjectId || preferred?.id || ''
  return activeProjectId.value
}

function selectProject(id) {
  activeProjectId.value = id
  emit('select-project', id)
}

async function loadSub() {
  if (props.sub === 'list') {
    if (!list.items.length) {
      loadList()
    }
    return
  }
  const id = ensureSelection()
  if (!id) {
    return
  }
  await loadBundle(id)
  if (props.sub === 'charter') {
    await loadCharter(id)
  }
}

function search(values) {
  Object.assign(filters, values)
  page.value = 1
  loadList()
}

function reset() {
  Object.assign(filters, { keyword: '', status: 'ALL', type: 'ALL', manager: 'ALL' })
  page.value = 1
  loadList()
}

function changePage(value) {
  page.value = value
  loadList()
}

function changeSize(value) {
  size.value = value
  page.value = 1
  loadList()
}

async function openDetail(item) {
  detail.open = true
  await loadBundle(item.id)
}

async function submitProject(item) {
  try {
    await client.value.submitProject(item.id)
    showToast(`「${item.name}」已提交立项审批`)
    await loadList()
    if (bundle.project?.id === item.id) {
      await loadBundle(item.id)
    }
  } catch (error) {
    showToast(`提交失败：${error.message}`)
  }
}

function openApproval(item) {
  approvalTarget.value = item
  approval.error = ''
}

async function submitApproval(body) {
  if (!approvalTarget.value) {
    return
  }
  approval.submitting = true
  approval.error = ''
  try {
    await client.value.approveProject(approvalTarget.value.id, body)
    showToast(body.decision === 'REJECT'
      ? `「${approvalTarget.value.name}」立项申请已驳回`
      : `「${approvalTarget.value.name}」立项审批已通过`)
    approvalTarget.value = null
    await loadList()
    if (bundle.project?.id) {
      await loadBundle(bundle.project.id)
    }
  } catch (error) {
    approval.error = error.message
  } finally {
    approval.submitting = false
  }
}

function openCreate() {
  formState.open = true
  formState.project = null
  formState.error = ''
}

function openEdit(project) {
  formState.open = true
  formState.project = project
  formState.error = ''
}

async function submitForm(body) {
  formState.submitting = true
  formState.error = ''
  try {
    if (formState.project) {
      await client.value.updateProject(formState.project.id, body)
      showToast('项目信息已更新')
      formState.open = false
      await loadList()
      if (bundle.project?.id === formState.project.id) {
        await loadBundle(formState.project.id)
      }
    } else {
      const created = await client.value.createProject(body)
      showToast(`项目「${created.name}」已创建，可提交立项审批`)
      formState.open = false
      await loadList()
      emit('projects-changed')
      activeProjectId.value = created.id
      detail.open = true
      await loadBundle(created.id)
    }
  } catch (error) {
    formState.error = error.message
  } finally {
    formState.submitting = false
  }
}

async function saveCharter(body) {
  charter.saving = true
  charter.saveError = ''
  try {
    charter.data = await client.value.saveCharter(activeProjectId.value, body)
    showToast('项目章程已保存')
    await loadBundle(activeProjectId.value)
    await loadList()
  } catch (error) {
    charter.saveError = error.message
    showToast(`章程保存失败：${error.message}`)
  } finally {
    charter.saving = false
  }
}

async function createTask(body) {
  saving.task = true
  saving.taskError = ''
  try {
    await client.value.createTask(activeProjectId.value, body)
    showToast('任务已创建')
    await loadBundle(activeProjectId.value)
    await loadList()
  } catch (error) {
    saving.taskError = error.message
  } finally {
    saving.task = false
  }
}

async function updateTask(taskId, body) {
  saving.task = true
  saving.taskError = ''
  try {
    await client.value.updateTask(taskId, body)
    showToast('任务已更新')
    await loadBundle(activeProjectId.value)
    await loadList()
  } catch (error) {
    saving.taskError = error.message
  } finally {
    saving.task = false
  }
}

async function createMilestone(body) {
  saving.milestone = true
  try {
    await client.value.createMilestone(activeProjectId.value, body)
    showToast('里程碑已创建')
    await loadBundle(activeProjectId.value)
  } catch (error) {
    showToast(`里程碑创建失败：${error.message}`)
  } finally {
    saving.milestone = false
  }
}

async function reachMilestone(milestone) {
  saving.milestone = true
  try {
    await client.value.reachMilestone(activeProjectId.value, milestone.id, {})
    showToast(`里程碑「${milestone.name}」已达成`)
    await loadBundle(activeProjectId.value)
  } catch (error) {
    showToast(`里程碑达成失败：${error.message}`)
  } finally {
    saving.milestone = false
  }
}

async function createBaseline() {
  saving.baseline = true
  try {
    await client.value.createBaseline(activeProjectId.value, {})
    showToast('已按当前范围、进度与预算冻结新基线')
    await loadBundle(activeProjectId.value)
  } catch (error) {
    showToast(`基线冻结失败：${error.message}`)
  } finally {
    saving.baseline = false
  }
}

async function approveBaseline(baseline) {
  saving.baseline = true
  try {
    await client.value.approveBaseline(activeProjectId.value, baseline.id)
    showToast(`基线 ${baseline.version} 已审批生效`)
    await loadBundle(activeProjectId.value)
  } catch (error) {
    showToast(`基线审批失败：${error.message}`)
  } finally {
    saving.baseline = false
  }
}

async function saveBudget(body) {
  saving.budget = true
  saving.error = ''
  try {
    await client.value.saveBudget(activeProjectId.value, body)
    showToast('项目预算已保存')
    await loadBundle(activeProjectId.value)
    await loadList()
  } catch (error) {
    saving.error = error.message
    showToast(`预算保存失败：${error.message}`)
  } finally {
    saving.budget = false
  }
}

async function saveResources(rows) {
  saving.resource = true
  saving.error = ''
  try {
    await client.value.saveResources(activeProjectId.value, rows)
    showToast('资源计划已保存')
    await loadBundle(activeProjectId.value)
  } catch (error) {
    saving.error = error.message
    showToast(`资源计划保存失败：${error.message}`)
  } finally {
    saving.resource = false
  }
}

function retryBundle() {
  loadBundle(activeProjectId.value)
}

function retryCharter() {
  loadCharter(activeProjectId.value)
}

watch(() => props.sub, () => {
  loadSub()
})

watch(activeProjectId, id => {
  if (id) {
    loadBundle(id)
    if (props.sub === 'charter') {
      loadCharter(id)
    }
    emit('select-project', id)
  }
})

// 项目清单异步到达后补齐选择，确保深链与首屏都能加载计划数据
watch(() => props.projectOptions, list => {
  if (!list.length) {
    return
  }
  if (props.sub !== 'list' && !activeProjectId.value) {
    loadSub()
  }
})

onMounted(() => {
  if (props.initialProjectId) {
    activeProjectId.value = props.initialProjectId
    if (props.sub === 'list' && props.autoOpenDetail) {
      detail.open = true
      loadBundle(props.initialProjectId)
      loadList()
      return
    }
  }
  loadSub()
})
</script>

<template>
  <section>
    <ProjectListView
      v-if="sub === 'list'"
      :items="list.items"
      :total="list.total"
      :page="page"
      :size="size"
      :loading="list.loading"
      :error="list.error"
      :filters="filters"
      :summary="list.summary"
      :can-write="canWrite"
      :can-approve="canApprove"
      :permission-notes="permissionNotes"
      @search="search"
      @reset="reset"
      @page-change="changePage"
      @size-change="changeSize"
      @view="openDetail"
      @create="openCreate"
      @submit="submitProject"
      @approve="openApproval"
      @retry="loadList"
    />

    <template v-else>
      <div class="pm-project-picker">
        <label class="pm-field">
          <span class="pm-field-label">当前项目</span>
          <select
            class="pm-select"
            :value="activeProjectId"
            aria-label="切换项目"
            @change="selectProject($event.target.value)"
          >
            <option v-for="item in projectOptions" :key="item.id" :value="item.id">
              {{ item.no }} · {{ item.name }}
            </option>
          </select>
        </label>
        <span v-if="activeProject" class="pm-muted" style="font-size: 11.5px;">
          {{ activeProject.manager }} · {{ activeProject.department }} ·
          计划 {{ activeProject.startDate }} ~ {{ activeProject.endDate }}
        </span>
      </div>

      <CharterView
        v-if="sub === 'charter'"
        :project="bundle.project"
        :charter="charter.data"
        :loading="bundle.loading || charter.loading"
        :error="bundle.error || charter.error"
        :saving="charter.saving"
        :can-edit="actionStates.charter.allowed && actionStates.charter.visible"
        @retry="retryCharter"
        @save="saveCharter"
      />

      <WbsView
        v-else-if="sub === 'wbs'"
        :project="bundle.project"
        :tasks="bundle.project?.tasks || []"
        :milestones="bundle.project?.milestones || []"
        :owners="meta.taskOwners || []"
        :loading="bundle.loading"
        :error="bundle.error"
        :saving="saving.task"
        :save-error="saving.taskError"
        :permission-set="permissionSet"
        @retry="retryBundle"
        @create="createTask"
        @update="updateTask"
      />

      <ScheduleView
        v-else-if="sub === 'schedule'"
        :project="bundle.project"
        :tasks="bundle.project?.tasks || []"
        :milestones="bundle.project?.milestones || []"
        :loading="bundle.loading"
        :error="bundle.error"
        :can-write="canWrite"
        :saving="saving.milestone"
        @retry="retryBundle"
        @create-milestone="createMilestone"
        @reach-milestone="reachMilestone"
      />

      <BaselineView
        v-else
        :project="bundle.project"
        :baselines="bundle.project?.baselines || []"
        :resources="bundle.project?.resources || []"
        :budget="bundle.project?.budget || {}"
        :loading="bundle.loading"
        :error="bundle.error"
        :can-baseline="canBaseline && actionStates.baseline.allowed"
        :can-write="canWrite && actionStates.edit.allowed"
        :saving="saving.baseline || saving.budget || saving.resource"
        :save-error="saving.error"
        :permission-set="permissionSet"
        @retry="retryBundle"
        @create-baseline="createBaseline"
        @approve-baseline="approveBaseline"
        @save-budget="saveBudget"
        @save-resources="saveResources"
      />
    </template>

    <DrawerShell
      v-if="detail.open"
      :title="bundle.project?.name || '项目详情'"
      :subtitle="`${bundle.project?.no || ''} · ${bundle.project?.customer || '内部项目'}`"
      wide
      @close="detail.open = false"
    >
      <ProjectDetail
        :project="bundle.project"
        :loading="bundle.loading"
        :error="bundle.error"
        :can-edit="actionStates.edit.allowed && actionStates.edit.visible"
        :can-submit="actionStates.submit.allowed && actionStates.submit.visible"
        :can-approve="actionStates.approve.allowed && actionStates.approve.visible"
        @retry="retryBundle"
        @edit="openEdit"
        @submit="submitProject"
        @approve="openApproval"
      />
    </DrawerShell>

    <ApprovalDialog
      v-if="approvalTarget"
      title="立项审批"
      :subtitle="`${approvalTarget.no} · ${approvalTarget.name}`"
      :submitting="approval.submitting"
      :error="approval.error"
      @close="approvalTarget = null"
      @submit="submitApproval"
    />

    <ProjectFormDialog
      v-if="formState.open"
      :project="formState.project"
      :submitting="formState.submitting"
      :error="formState.error"
      @close="formState.open = false"
      @submit="submitForm"
    />
  </section>
</template>
