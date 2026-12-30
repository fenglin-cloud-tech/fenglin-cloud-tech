<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onMounted, provide, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import ProjectModule from './components/project/ProjectModule.vue'
import ExecutionModule from './components/execution/ExecutionModule.vue'
import FinanceModule from './components/finance/FinanceModule.vue'
import ConstructionModule from './components/construction/ConstructionModule.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import { MODULES, MODULE_MAP, PERSONAS } from './constants'
import { createPermissionSet, findPersona, personaByPermissions, resolveViewMode } from './permissions'
import { today } from './format'

const props = defineProps({
  token: { type: String, default: '' },
  apiBase: { type: String, default: '' },
  tenantId: { type: String, default: '' },
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  permissions: { type: Array, default: () => [] },
  roles: { type: Array, default: () => [] },
  mock: { type: null, default: null },
  initialTab: { type: String, default: '' },
  initialSub: { type: String, default: '' },
  initialProject: { type: String, default: '' }
})

function readParam(key) {
  if (typeof window === 'undefined') {
    return ''
  }
  try {
    return new URLSearchParams(window.location.search).get(key) || ''
  } catch {
    return ''
  }
}

const basePermissions = computed(() =>
  (Array.isArray(props.permissions) ? props.permissions : []).filter(Boolean))

const mockEnabled = ref(
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled(Boolean(props.token)))

const personaLocked = basePermissions.value.some(item => item.startsWith('pm:'))
const personaKey = ref(
  personaLocked
    ? personaByPermissions(basePermissions.value).key
    : mockEnabled.value ? 'director' : '')

const initialPersona = readParam('persona')
if (mockEnabled.value && PERSONAS.some(item => item.key === initialPersona)) {
  personaKey.value = initialPersona
}

const effectivePermissions = computed(() => {
  if (mockEnabled.value && personaKey.value) {
    return findPersona(personaKey.value).permissions
  }
  return basePermissions.value
})

const permissionSet = computed(() => createPermissionSet(effectivePermissions.value))
const viewMode = computed(() => resolveViewMode(effectivePermissions.value))
const denied = computed(() => viewMode.value === 'denied')

const client = computed(() => createApi({
  token: props.token,
  tenantId: props.tenantId,
  apiBase: props.apiBase,
  mock: mockEnabled.value,
  userName: props.userName
}))

const meta = reactive({
  managers: [],
  taskOwners: [],
  departments: [],
  expenseCategories: [],
  procurementCategories: [],
  loading: false
})

const projects = reactive({ items: [], loading: false, error: '' })

const navGroups = computed(() => MODULES.map(module => ({
  ...module,
  tabs: module.tabs.filter(tab => permissionSet.value.has(tab.permission))
})).filter(module => module.tabs.length))

const allowedModules = computed(() => navGroups.value.map(module => module.key))

const initialTabKey = (props.initialTab || readParam('tab') || '').trim()
const activeModule = ref(
  allowedModules.value.includes(initialTabKey) ? initialTabKey : (allowedModules.value[0] || 'project'))

const activeSubs = reactive({
  project: 'list',
  execution: 'board',
  finance: 'cost',
  construction: 'wbs'
})

const requestedSub = (props.initialSub || readParam('sub') || '').trim()
if (requestedSub) {
  const module = MODULE_MAP[activeModule.value]
  if (module?.tabs.some(tab => tab.key === requestedSub)) {
    activeSubs[activeModule.value] = requestedSub
  }
}

const activeSub = computed({
  get: () => {
    const module = MODULE_MAP[activeModule.value]
    const allowed = module?.tabs.filter(tab => permissionSet.value.has(tab.permission)).map(tab => tab.key) || []
    return allowed.includes(activeSubs[activeModule.value])
      ? activeSubs[activeModule.value]
      : (allowed[0] || '')
  },
  set: value => {
    activeSubs[activeModule.value] = value
  }
})

const currentModule = computed(() => MODULE_MAP[activeModule.value] || MODULES[0])
const currentTabMeta = computed(() =>
  currentModule.value.tabs.find(tab => tab.key === activeSub.value) || currentModule.value.tabs[0])

const moduleKey = ref(0)
const refreshKey = computed(() => `${activeModule.value}-${activeSub.value}-${moduleKey.value}-${mockEnabled.value}`)

const initialProjectId = (props.initialProject || readParam('project') || '').trim()
const deepLinkProjectId = initialProjectId
const selectedProjectId = ref(initialProjectId)

const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

provide('pm', {
  client,
  permissionSet,
  showToast,
  userName: props.userName || '当前用户'
})

const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  return mockEnabled.value && personaKey.value ? `${findPersona(personaKey.value).label}视图` : ''
})

const projectOptions = computed(() => projects.items)

function setModule(key) {
  if (!allowedModules.value.includes(key)) {
    return
  }
  activeModule.value = key
}

function setSub(key) {
  const module = MODULE_MAP[activeModule.value]
  if (!module?.tabs.some(tab => tab.key === key && permissionSet.value.has(tab.permission))) {
    return
  }
  activeSub.value = key
}

function selectProject(id) {
  selectedProjectId.value = id
}

function refreshAll() {
  moduleKey.value += 1
  loadMeta()
  loadProjects()
  showToast('已刷新当前页签数据')
}

async function loadMeta() {
  meta.loading = true
  try {
    const data = await client.value.meta()
    meta.managers = data?.managers?.length ? data.managers : (props.userName ? [props.userName] : [])
    meta.taskOwners = data?.taskOwners?.length ? data.taskOwners : (props.userName ? [props.userName] : [])
    meta.departments = data?.departments || []
    meta.expenseCategories = data?.expenseCategories || []
    meta.procurementCategories = data?.procurementCategories || []
  } catch {
    meta.taskOwners = props.userName ? [props.userName] : []
  } finally {
    meta.loading = false
  }
}

async function loadProjects() {
  if (denied.value) {
    projects.items = []
    return
  }
  projects.loading = true
  projects.error = ''
  try {
    const data = await client.value.projects({ page: 1, size: 100 })
    projects.items = (data.items || []).map(item => ({
      id: item.id,
      no: item.no,
      name: item.name,
      status: item.status,
      manager: item.manager,
      department: item.department,
      progress: item.progress,
      startDate: item.startDate,
      endDate: item.endDate,
      contractAmount: item.contractAmount,
      customer: item.customer
    }))
  } catch (error) {
    projects.error = error.message
    projects.items = []
  } finally {
    projects.loading = false
  }
}

async function onProjectsChanged() {
  await loadProjects()
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  if (!mockEnabled.value) {
    personaKey.value = ''
  } else if (!personaKey.value) {
    personaKey.value = 'director'
  }
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'project'
  }
  moduleKey.value += 1
  loadMeta()
  loadProjects()
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/pm/**，请确认网关与项目域服务已就绪')
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'project'
  }
  moduleKey.value += 1
  loadProjects()
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function retryPermissions() {
  loadMeta()
  loadProjects()
  moduleKey.value += 1
  showToast('已重新检查权限与数据')
}

watch(() => props.permissions, () => {
  if (mockEnabled.value) {
    return
  }
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'project'
  }
})

onMounted(() => {
  loadMeta()
  loadProjects()
})
</script>

<template>
  <div class="pm-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'director'"
      :view-label="viewLabel"
      :show-persona="mockEnabled && !denied"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
    />

    <div v-if="denied" class="pm-main">
      <div class="pm-card pm-denied">
        <h3>无项目域微应用访问权限</h3>
        <p class="pm-muted">
          当前账号缺少项目域读取权限，无法查看立项与计划、执行与工时、成本与收入、施工计量。
          请联系租户管理员在角色中授予
          <code>pm:project:read</code>、<code>pm:task:read</code>、
          <code>pm:timesheet:read</code>、<code>pm:cost:read</code>
          或 <code>pm:revenue:read</code>。
        </p>
        <button class="pm-btn primary" type="button" style="margin-top: 16px;" @click="retryPermissions">
          重新检查权限
        </button>
      </div>
    </div>

    <div v-else class="pm-shell">
      <aside class="pm-side" aria-label="项目域微应用导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
        <button
          class="fl-side__toggle"
          type="button"
          :aria-expanded="String(!sidebar.collapsed)"
          :aria-label="sidebar.collapsed ? '展开侧栏' : '折叠侧栏'"
          :title="sidebar.collapsed ? '展开侧栏' : '折叠侧栏'"
          @click="toggleSidebar"
        >
          <span aria-hidden="true">{{ sidebar.collapsed ? '»' : '«' }}</span>
          <span v-if="!sidebar.collapsed">收起</span>
        </button>

        <div v-for="module in navGroups" :key="module.key" class="pm-nav-group">
          <button
            class="pm-nav-module"
            :class="{ active: activeModule === module.key }"
            type="button"
            @click="setModule(module.key)"
          >
            <span class="pm-nav-icon" aria-hidden="true">{{ module.icon }}</span>
            <span class="pm-nav-module-text">
              <strong>{{ module.label }}</strong>
              <em>{{ module.tabs.length }} 个场景</em>
            </span>
          </button>
          <div v-if="activeModule === module.key" class="pm-nav-sub">
            <button
              v-for="tab in module.tabs"
              :key="tab.key"
              class="pm-nav-item"
              :class="{ active: activeSub === tab.key }"
              type="button"
              @click="setSub(tab.key)"
            >
              {{ tab.label }}
            </button>
          </div>
        </div>
        <div class="pm-side-foot">
          <strong>项目域 · 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          权限 {{ effectivePermissions.length }} 项 · {{ today() }}<br />
          立项 / 计划 / 执行 / 工时 / 成本 / 收入 / 施工计量统一工作台
        </div>
      </aside>

      <main class="pm-main">
        <header class="pm-page-head">
          <div>
            <div class="pm-page-title">
              <span class="pm-kicker">{{ currentModule.kicker }}</span>
              <h1>{{ currentModule.label }}</h1>
              <span class="pm-page-sub">{{ currentTabMeta?.label }}</span>
            </div>
            <p class="pm-page-desc">{{ currentModule.desc }}</p>
          </div>
          <div class="pm-page-actions">
            <span class="pm-muted" style="font-size: 11.5px;">{{ currentModule.label }} · 租户隔离</span>
            <button class="pm-btn small" type="button" @click="refreshAll">刷新</button>
          </div>
        </header>

        <ProjectModule
          v-if="activeModule === 'project'"
          :key="`project-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
          :project-options="projectOptions"
          :initial-project-id="selectedProjectId"
          :auto-open-detail="Boolean(deepLinkProjectId)"
          @sub-change="setSub"
          @select-project="selectProject"
          @projects-changed="onProjectsChanged"
        />

        <ExecutionModule
          v-else-if="activeModule === 'execution'"
          :key="`execution-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
          :project-options="projectOptions"
          :initial-project-id="selectedProjectId"
          :user-name="userName"
          @sub-change="setSub"
          @select-project="selectProject"
        />

        <FinanceModule
          v-else-if="activeModule === 'finance'"
          :key="`finance-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
          :project-options="projectOptions"
          :initial-project-id="selectedProjectId"
          @select-project="selectProject"
        />

        <ConstructionModule
          v-else
          :key="`construction-${refreshKey}`"
          :sub="activeSub"
          :permission-set="permissionSet"
          :project-options="projectOptions"
          :initial-project-id="selectedProjectId"
          @select-project="selectProject"
        />

        <footer class="pm-app-foot">
          <span>权限口径：<code>pm:project:*</code> · <code>pm:task:*</code> · <code>pm:timesheet:*</code> · <code>pm:cost:*</code> · <code>pm:revenue:*</code></span>
          <span>数据模式：{{ mockEnabled ? '演示数据（可在右上角切换真实接口）' : '真实接口 /api/pm/**' }}</span>
        </footer>
      </main>
    </div>

    <div v-if="toast" class="pm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
