<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import AppHeader from './components/AppHeader.vue'
import OrgView from './components/OrgView.vue'
import RosterView from './components/RosterView.vue'
import EmployeeDetail from './components/EmployeeDetail.vue'
import DirectoryView from './components/DirectoryView.vue'
import EmployeeForm from './components/EmployeeForm.vue'
import StatusState from './components/StatusState.vue'
import AttendanceView from './attendance/AttendanceView.vue'
import RecruitView from './recruit/RecruitView.vue'
import PerformanceView from './performance/PerformanceView.vue'
import TrainingView from './training/TrainingView.vue'
import { toCandidateConvertRequest } from './recruit/backend'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import {
  HCM_PERMISSIONS,
  createPermissionSet,
  findPersona,
  personaByPermissions,
  resolveViewMode
} from './permissions'
import { PERSONAS, SELF_TABS, TAB_PERMISSION_LABELS, TABS } from './constants'

const props = defineProps({
  token: { type: String, default: '' },
  apiBase: { type: String, default: '' },
  tenantId: { type: String, default: '' },
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  permissions: { type: Array, default: () => [] },
  roles: { type: Array, default: () => [] },
  mock: { type: Boolean, default: false }
})

const basePermissions = computed(() =>
  (Array.isArray(props.permissions) ? props.permissions : []).filter(Boolean)
)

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

function readMockFlag() {
  const flag = readParam('hcmMock') || readParam('mock')
  if (flag === '0' || flag === 'false') {
    return false
  }
  if (flag === '1' || flag === 'true') {
    return true
  }
  return null
}

// URL 显式 mock 开关优先（便于独立预览真实接口），其次由工作台注入的 mock 属性决定
const mockEnabled = ref(readMockFlag() ?? (props.mock ? true : isMockEnabled(Boolean(props.token))))

const personaKey = ref(
  basePermissions.value.some(item => item.startsWith('hcm:'))
    ? personaByPermissions(basePermissions.value).key
    : (mockEnabled.value ? 'hr' : '')
)

// 演示视角深链：?persona=hr|manager|self（仅演示数据模式生效）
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
const isMock = computed(() => mockEnabled.value)

const client = computed(() => createApi({
  token: props.token,
  userName: props.userName,
  apiBase: props.apiBase,
  mock: mockEnabled.value
}))

const activeTab = ref(resolveInitialTab())
const attendanceSection = readParam('att')
const recruitSection = readParam('rsec')
const performanceSection = readParam('psec')
const trainingSection = readParam('tsection')
const recruitCandidateId = readParam('candidate')
const performanceCycleId = readParam('cycle')
const tabs = computed(() => {
  const base = viewMode.value === 'self' ? [...SELF_TABS] : [...TABS]
  // 员工自助视图按权限补充可访问的业务页签（如招聘、绩效），无权限页签不展示
  if (viewMode.value === 'self') {
    TABS.filter(tab => tab.permission && permissionSet.value.has(tab.permission))
      .forEach(tab => {
        if (!base.some(item => item.key === tab.key)) {
          base.splice(1, 0, tab)
        }
      })
  }
  return base
})

function canTab(tab) {
  return !tab.permission || permissionSet.value.has(tab.permission)
}

function resolveInitialTab() {
  const requested = [...TABS, ...SELF_TABS].find(item => item.key === readParam('tab'))
  if (requested) {
    const allowed = !requested.permission || permissionSet.value.has(requested.permission)
    if (allowed) {
      return requested.key
    }
  }
  return viewMode.value === 'self' ? 'me' : 'org'
}

const viewLabel = computed(() => {
  if (viewMode.value === 'admin') return 'HR 管理员视图'
  if (viewMode.value === 'manager') return '部门经理简化视图'
  if (viewMode.value === 'self') return '员工自助视图'
  return ''
})

const showAttendance = computed(() => activeTab.value === 'attendance')
const showRecruit = computed(() => activeTab.value === 'recruit')
const showPerformance = computed(() => activeTab.value === 'performance')
const showTraining = computed(() => activeTab.value === 'training')
const headerTitle = computed(() => {
  if (showRecruit.value) return '招聘与人才'
  if (showPerformance.value) return '绩效与目标'
  if (showTraining.value) return '培训与学习'
  return showAttendance.value ? '考勤与排班' : '组织人事'
})
const headerSubtitle = computed(() => {
  if (showRecruit.value) {
    return '招聘需求 · 候选人管道 · 面试反馈 · Offer 审批 · 转员工'
  }
  if (showPerformance.value) {
    return '绩效周期 · 目标与 OKR · 自评互评 · 校准与结果'
  }
  if (showTraining.value) {
    return '课程课件 · 讲师 · 计划预算 · 报名审批 · 排课签到 · 考试证书 · 合规完成率'
  }
  return showAttendance.value
    ? '今日打卡 · 我的考勤 · 请假加班 · 异常申诉 · 团队与月结'
    : '组织架构 · 编制 · 员工全生命周期 · 通讯录'
})

const meta = ref({ departments: [], positions: [] })
const attendanceMeta = ref(null)
const attendanceKey = ref(0)
const tree = ref([])
const treeTotals = ref(null)
const orgLoading = ref(true)
const orgError = ref('')
const selectedDepartmentId = ref('')

const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')
const selectedEmployeeId = ref('')

const roster = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  filters: { keyword: '', departmentId: '', status: 'ALL' }
})

const directory = reactive({ items: [], loading: false, error: '' })

const form = reactive({ open: false, mode: 'onboard', employee: null, prefill: null, key: 0 })
const recruitKey = ref(0)
const performanceKey = ref(0)
const trainingKey = ref(0)
const pendingConversion = ref(null)
const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

function can(permission) {
  return permissionSet.value.has(permission)
}

function flattenDepartments(list) {
  const children = new Map()
  list.forEach(item => {
    const key = item.parentId || '__root__'
    if (!children.has(key)) {
      children.set(key, [])
    }
    children.get(key).push(item)
  })
  const result = []
  function walk(parentKey, depth) {
    ;(children.get(parentKey) || []).forEach(item => {
      result.push({ id: item.id, name: item.name, depth })
      walk(item.id, depth + 1)
    })
  }
  walk('__root__', 0)
  return result
}

const departmentOptions = computed(() => {
  if (meta.value.departments?.length) {
    return flattenDepartments(meta.value.departments)
  }
  const result = []
  function walk(nodes, depth) {
    nodes.forEach(node => {
      result.push({ id: node.id, name: node.name, depth })
      walk(node.children || [], depth + 1)
    })
  }
  walk(tree.value, 0)
  return result
})

const positionOptions = computed(() => {
  if (meta.value.positions?.length) {
    return meta.value.positions
  }
  const result = []
  function walk(nodes) {
    nodes.forEach(node => {
      ;(node.positions || []).forEach(position => {
        result.push({ ...position, departmentId: position.departmentId || node.id })
      })
      walk(node.children || [])
    })
  }
  walk(tree.value)
  return result
})

const scopedDepartmentId = computed(() =>
  mockEnabled.value && personaKey.value ? findPersona(personaKey.value).scopeDepartmentId || '' : ''
)

const scopeLabel = computed(() => {
  if (viewMode.value !== 'manager' || !scopedDepartmentId.value) {
    return ''
  }
  const name = departmentOptions.value.find(item => item.id === scopedDepartmentId.value)?.name
  return `部门经理视角：仅展示${name ? `「${name}」` : '本部门'}员工；离职办理与组织调整需由 HR 执行。`
})

async function loadMeta() {
  try {
    const data = await client.value.metaOptions()
    if (data) {
      meta.value = data
    }
  } catch {
    // 元数据失败不阻塞主流程，表单使用内置选项
  }
}

async function loadAttendanceMeta() {
  try {
    attendanceMeta.value = await client.value.attendanceMeta()
  } catch {
    // 考勤元数据失败时组件回退到内置班次与地点选项
    attendanceMeta.value = null
  }
}

async function loadOrg() {
  orgLoading.value = true
  orgError.value = ''
  try {
    const data = await client.value.orgTree()
    tree.value = data?.departments || []
    treeTotals.value = data?.totals || null
    if (!selectedDepartmentId.value) {
      selectedDepartmentId.value = firstDepartmentWithPositions(tree.value) || tree.value[0]?.id || ''
    }
  } catch (e) {
    orgError.value = e.message || '组织架构加载失败'
  } finally {
    orgLoading.value = false
  }
}

function firstDepartmentWithPositions(nodes) {
  for (const node of nodes) {
    const hit = firstDepartmentWithPositions(node.children || [])
    if (hit) {
      return hit
    }
    if ((node.positions || []).length) {
      return node.id
    }
  }
  return ''
}

async function loadRoster(page = roster.page) {
  roster.loading = true
  roster.error = ''
  try {
    const data = await client.value.employees({
      keyword: roster.filters.keyword,
      departmentId: roster.filters.departmentId,
      status: roster.filters.status,
      page,
      size: roster.size
    })
    roster.items = data?.items || []
    roster.total = data?.total || 0
    roster.page = data?.page || page
  } catch (e) {
    roster.error = e.message || '花名册加载失败'
  } finally {
    roster.loading = false
  }
}

async function loadDirectory() {
  directory.loading = true
  directory.error = ''
  try {
    const data = await client.value.directory({ page: 1, size: 100 })
    directory.items = data?.items || []
  } catch (e) {
    directory.error = e.message || '通讯录加载失败'
  } finally {
    directory.loading = false
  }
}

async function loadDetail(id) {
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await client.value.employee(id)
  } catch (e) {
    detail.value = null
    detailError.value = e.message || '员工档案加载失败'
  } finally {
    detailLoading.value = false
  }
}

async function loadSelf(force = false) {
  if (!force && detail.value) {
    return
  }
  detailLoading.value = true
  detailError.value = ''
  try {
    const keyword = props.userName || ''
    const data = await client.value.employees({ keyword, page: 1, size: 1 })
    let employee = data?.items?.[0]
    if (!employee) {
      const fallback = await client.value.employees({ page: 1, size: 1 })
      employee = fallback?.items?.[0]
    }
    if (!employee) {
      throw new Error('未找到与当前账号关联的员工档案')
    }
    selectedEmployeeId.value = employee.id
    await loadDetail(employee.id)
  } catch (e) {
    detail.value = null
    detailError.value = e.message || '员工档案加载失败'
    detailLoading.value = false
  }
}

function openTab(tab) {
  if (!canTab(tab)) {
    const reason = TAB_PERMISSION_LABELS[tab.permission] || tab.permission
    showToast(`无法打开「${tab.label}」：当前账号缺少 ${tab.permission} 权限（${reason}）`)
    return
  }
  switchTab(tab.key)
}

function switchTab(key) {
  activeTab.value = key
  selectedEmployeeId.value = ''
  if (key !== 'me') {
    detail.value = null
  }
  if (key === 'roster') {
    loadRoster(1)
  }
  if (key === 'directory') {
    loadDirectory()
  }
  if (key === 'me') {
    loadSelf(true)
  }
  if (key === 'attendance' && !attendanceMeta.value) {
    loadAttendanceMeta()
  }
}

function openEmployee(id) {
  activeTab.value = 'roster'
  selectedEmployeeId.value = id
  loadDetail(id)
}

function searchRoster(filters) {
  roster.filters = { ...filters }
  loadRoster(1)
}

function resetRoster() {
  roster.filters = {
    keyword: '',
    departmentId: scopedDepartmentId.value || '',
    status: 'ALL'
  }
  loadRoster(1)
}

function openForm(mode, employee = null, prefill = null) {
  form.mode = mode
  form.employee = employee
  form.prefill = prefill
  form.open = true
  form.key += 1
}

function closeForm() {
  form.open = false
  form.employee = null
  form.prefill = null
  pendingConversion.value = null
}

// 招聘「转员工」入口：带候选人信息打开入职办理，提交入职后回写招聘状态
function handleCandidateConvert(candidate) {
  if (!candidate) {
    return
  }
  pendingConversion.value = candidate
  openForm('onboard', null, {
    name: candidate.name || '',
    gender: candidate.gender || '男',
    phone: candidate.phone || '',
    email: candidate.email || '',
    departmentId: candidate.departmentId || '',
    positionId: candidate.positionId || '',
    employmentType: '全职'
  })
  showToast(`已带出候选人「${candidate.name}」的入职信息，请补充工号与入职日期后提交`)
}

async function handleFormSubmit(payload) {
  const mode = form.mode
  if (mode === 'onboard') {
    const conversion = pendingConversion.value
    if (conversion) {
      // 转员工由后端 convert 接口一次性完成建档、开通 IAM 与回写招聘状态
      const detail = await client.value.convertCandidate(
        conversion.id, toCandidateConvertRequest(payload))
      return {
        employee: {
          id: detail?.candidate?.convertedEmployeeId || '',
          name: payload.name,
          employeeNo: payload.employeeNo
        },
        candidate: detail?.candidate || null
      }
    }
    return client.value.createEmployee(payload)
  }
  const id = form.employee?.id
  if (mode === 'regularize') {
    return client.value.regularize(id, payload)
  }
  if (mode === 'transfer') {
    return client.value.transfer(id, payload)
  }
  return client.value.offboard(id, payload)
}

function onFormSubmitted(result) {
  const employee = result?.employee || result
  const conversion = pendingConversion.value
  pendingConversion.value = null
  if (conversion) {
    recruitKey.value += 1
    showToast(`候选人「${conversion.name}」已转为员工：${employee?.name || ''} ${employee?.employeeNo || ''}`.trim())
  } else {
    showToast(`${form.mode === 'onboard' ? '入职办理' : '员工变更'}已提交：${employee?.name || ''} ${employee?.employeeNo || ''}`.trim())
  }
  loadOrg()
  if (activeTab.value === 'roster') {
    loadRoster(roster.page)
  }
  if (activeTab.value === 'me') {
    loadSelf(true)
  }
  if (selectedEmployeeId.value && employee?.id === selectedEmployeeId.value) {
    loadDetail(employee.id)
  }
  if (directory.items.length) {
    loadDirectory()
  }
}

function onFormView(employee) {
  if (employee?.id) {
    openEmployee(employee.id)
  }
}

async function saveDepartment(id, payload) {
  if (id) {
    return client.value.updateDepartment(id, payload)
  }
  return client.value.createDepartment(payload)
}

async function savePosition(id, payload) {
  if (id) {
    return client.value.updatePosition(id, payload)
  }
  return client.value.createPosition(payload)
}

function onOrgSaved(event) {
  showToast(event?.type === 'position' ? '岗位编制已保存' : '部门信息已保存')
  loadOrg()
  if (event?.type === 'department' && event.mode === 'create' && event.item?.id) {
    selectedDepartmentId.value = event.item.id
  }
  if (meta.value.departments?.length) {
    loadMeta()
  }
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  roster.filters = {
    keyword: '',
    departmentId: persona.scopeDepartmentId || '',
    status: 'ALL'
  }
  selectedEmployeeId.value = ''
  detail.value = null
  if (['attendance', 'recruit', 'performance', 'training'].includes(activeTab.value)) {
    const current = [...TABS, ...SELF_TABS].find(item => item.key === activeTab.value)
    if (current?.permission && !persona.permissions.includes(current.permission)) {
      activeTab.value = key === 'self' ? 'me' : 'org'
      if (key === 'self') {
        loadSelf(true)
      }
    } else if (activeTab.value === 'attendance') {
      attendanceKey.value += 1
    } else if (activeTab.value === 'recruit') {
      recruitKey.value += 1
    } else if (activeTab.value === 'training') {
      trainingKey.value += 1
    } else {
      performanceKey.value += 1
    }
    showToast(`已切换到「${persona.label}」视角（演示）`)
    return
  }
  if (key === 'self') {
    activeTab.value = 'me'
    loadSelf(true)
  } else if (key === 'manager') {
    activeTab.value = 'roster'
    loadRoster(1)
  } else {
    activeTab.value = 'org'
  }
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function resetData() {
  tree.value = []
  treeTotals.value = null
  selectedDepartmentId.value = ''
  roster.items = []
  roster.total = 0
  roster.page = 1
  directory.items = []
  detail.value = null
  selectedEmployeeId.value = ''
  orgError.value = ''
  roster.error = ''
  directory.error = ''
  attendanceMeta.value = null
  attendanceKey.value += 1
  recruitKey.value += 1
  performanceKey.value += 1
  trainingKey.value += 1
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  resetData()
  loadMeta()
  loadOrg()
  if (activeTab.value === 'roster') {
    loadRoster(1)
  }
  if (activeTab.value === 'directory') {
    loadDirectory()
  }
  if (activeTab.value === 'me') {
    loadSelf(true)
  }
  showToast(mockEnabled.value ? '已切换到演示数据' : '已切换到真实接口 /api/hcm/**，请确认网关已就绪')
}

function refreshAll() {
  loadMeta()
  loadOrg()
  if (activeTab.value === 'roster') {
    loadRoster(roster.page)
  }
  if (activeTab.value === 'directory') {
    loadDirectory()
  }
  if (activeTab.value === 'me') {
    loadSelf(true)
  }
  if (activeTab.value === 'attendance') {
    loadAttendanceMeta()
    attendanceKey.value += 1
  }
  if (activeTab.value === 'recruit') {
    recruitKey.value += 1
  }
  if (activeTab.value === 'performance') {
    performanceKey.value += 1
  }
  if (activeTab.value === 'training') {
    trainingKey.value += 1
  }
}

onMounted(() => {
  loadMeta()
  loadOrg()
  if (viewMode.value === 'self') {
    loadSelf()
  }
  if (activeTab.value === 'attendance') {
    loadAttendanceMeta()
  }
  // 深链直接进入花名册 / 通讯录时，首次挂载即加载数据（否则列表恒为空态）
  if (activeTab.value === 'roster') {
    loadRoster(1)
  }
  if (activeTab.value === 'directory') {
    loadDirectory()
  }
})

onBeforeUnmount(() => {
  clearTimeout(toastTimer)
})
</script>

<template>
  <div class="hcm-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'hr'"
      :view-label="viewLabel"
      :title="headerTitle"
      :subtitle="headerSubtitle"
      :show-persona="mockEnabled && viewMode !== 'denied'"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
    />

    <div v-if="viewMode === 'denied'" class="hcm-card hcm-denied">
      <h3>无组织人事访问权限</h3>
      <p class="hcm-muted">
        当前账号缺少 <code>hcm:read</code> 权限，无法查看组织架构与员工信息。请联系租户管理员在角色中授予组织人事权限。
      </p>
      <button class="hcm-btn" type="button" @click="refreshAll">重新检查权限</button>
    </div>

    <template v-else>
      <div class="hcm-tabbar">
        <nav class="hcm-tabs" aria-label="组织人事导航">
          <button
            v-for="tab in tabs"
            :key="tab.key"
            class="hcm-tab"
            :class="{ active: activeTab === tab.key, 'is-locked': !canTab(tab) }"
            type="button"
            :aria-disabled="!canTab(tab)"
            :title="canTab(tab) ? tab.label : `缺少 ${tab.permission} 权限，无法打开${tab.label}`"
            @click="openTab(tab)"
          >
            {{ tab.label }}
            <span v-if="!canTab(tab)" class="hcm-tab-lock">无权限</span>
          </button>
        </nav>
        <button class="hcm-btn small" type="button" @click="refreshAll">刷新</button>
      </div>

      <main class="hcm-content">
        <OrgView
          v-if="activeTab === 'org'"
          :tree="tree"
          :totals="treeTotals"
          :loading="orgLoading"
          :error="orgError"
          :selected-id="selectedDepartmentId"
          :can-org-write="can(HCM_PERMISSIONS.ORG_WRITE)"
          :can-employee-write="can(HCM_PERMISSIONS.EMPLOYEE_WRITE)"
          :save-department="saveDepartment"
          :save-position="savePosition"
          @retry="loadOrg"
          @select="selectedDepartmentId = $event"
          @saved="onOrgSaved"
          @onboard="openForm('onboard')"
        />

        <EmployeeDetail
          v-else-if="activeTab === 'me'"
          :detail="detail"
          :loading="detailLoading"
          :error="detailError"
          :can-write="false"
          :can-offboard="false"
          self-mode
          @retry="loadSelf(true)"
        />

        <EmployeeDetail
          v-else-if="activeTab === 'roster' && selectedEmployeeId"
          :detail="detail"
          :loading="detailLoading"
          :error="detailError"
          :can-write="can(HCM_PERMISSIONS.EMPLOYEE_WRITE)"
          :can-offboard="can(HCM_PERMISSIONS.OFFBOARD)"
          @retry="loadDetail(selectedEmployeeId)"
          @back="selectedEmployeeId = ''; detail = null; loadRoster(roster.page)"
          @action="openForm($event, detail?.employee)"
        />

        <RosterView
          v-else-if="activeTab === 'roster'"
          :items="roster.items"
          :total="roster.total"
          :page="roster.page"
          :size="roster.size"
          :loading="roster.loading"
          :error="roster.error"
          :filters="roster.filters"
          :departments="departmentOptions"
          :can-write="can(HCM_PERMISSIONS.EMPLOYEE_WRITE)"
          :scope-label="scopeLabel"
          :locked-department-id="scopedDepartmentId"
          @search="searchRoster"
          @reset="resetRoster"
          @page-change="loadRoster"
          @view="openEmployee"
          @onboard="openForm('onboard')"
        />

        <DirectoryView
          v-else-if="activeTab === 'directory'"
          :items="directory.items"
          :departments="departmentOptions"
          :loading="directory.loading"
          :error="directory.error"
          :can-view-detail="viewMode !== 'self'"
          @retry="loadDirectory"
          @view="openEmployee"
        />

        <RecruitView
          v-else-if="activeTab === 'recruit'"
          :key="`recruit-${recruitKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :initial-section="recruitSection"
          :initial-candidate-id="recruitCandidateId"
          :departments="departmentOptions"
          :positions="positionOptions"
          @convert="handleCandidateConvert"
          @changed="loadOrg"
        />

        <PerformanceView
          v-else-if="activeTab === 'performance'"
          :key="`performance-${performanceKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :initial-section="performanceSection"
          :initial-cycle-id="performanceCycleId"
        />

        <TrainingView
          v-else-if="activeTab === 'training'"
          :key="`training-${trainingKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :initial-section="trainingSection"
        />

        <AttendanceView
          v-else-if="activeTab === 'attendance'"
          :key="`attendance-${attendanceKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :meta="attendanceMeta"
          :initial-section="attendanceSection"
        />
      </main>
    </template>

    <EmployeeForm
      v-if="form.open"
      :key="form.key"
      :mode="form.mode"
      :employee="form.employee"
      :prefill="form.prefill"
      :departments="departmentOptions"
      :positions="positionOptions"
      :options="meta"
      :submit-handler="handleFormSubmit"
      @close="closeForm"
      @submitted="onFormSubmitted"
      @view="onFormView"
    />

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
