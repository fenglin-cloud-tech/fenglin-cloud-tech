<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onBeforeUnmount, onMounted, provide, reactive, ref } from 'vue'
import AppHeader from './components/AppHeader.vue'
import DashboardView from './components/DashboardView.vue'
import ContractListView from './components/ContractListView.vue'
import ContractDetail from './components/ContractDetail.vue'
import ContractFormDialog from './components/ContractFormDialog.vue'
import ContractActionDialog from './components/ContractActionDialog.vue'
import TemplateLibraryView from './components/TemplateLibraryView.vue'
import PartyView from './components/PartyView.vue'
import ReminderView from './components/ReminderView.vue'
import LegalWorkspace from './components/legal/LegalWorkspace.vue'
import AuditWorkspace from './components/audit/AuditWorkspace.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import { GRC_PERMISSIONS, NAV_GROUPS, PERSONAS, TABS } from './constants'
import {
  createPermissionSet,
  findPersona,
  personaByPermissions,
  resolveViewMode
} from './permissions'
import { today } from './format'

const props = defineProps({
  token: { type: String, default: '' },
  apiBase: { type: String, default: '' },
  tenantId: { type: String, default: '' },
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  permissions: { type: Array, default: () => [] },
  roles: { type: Array, default: () => [] },
  mock: { type: null, default: null }
})

const PAGE_META = {
  dashboard: {
    kicker: 'CONTRACT OVERVIEW',
    title: '合同看板',
    desc: '合同总数、执行中、待审批、即将到期与在管金额，一屏掌握合同全生命周期运行态势。'
  },
  contracts: {
    kicker: 'CONTRACT REGISTER',
    title: '合同列表',
    desc: '按类型、状态、相对方、负责人、到期日与关键词检索合同，进入详情办理审批、签署、变更、续签、终止与归档。'
  },
  reminders: {
    kicker: 'EXPIRY REMINDERS',
    title: '到期提醒',
    desc: '按 30 / 60 / 90 天窗口汇总即将到期与逾期合同，提前安排续签、终止或归档。'
  },
  templates: {
    kicker: 'TEMPLATE & CLAUSE',
    title: '模板与条款库',
    desc: '法务维护的标准合同模板与条款库，起草时按模板自动带出条款并按风险等级提示会签。'
  },
  parties: {
    kicker: 'COUNTERPARTY',
    title: '相对方',
    desc: '客户、供应商与合作伙伴的相对方档案、合作状态与合同金额分布，起草合同时直接引用。'
  },
  legal: {
    kicker: 'LEGAL & LITIGATION',
    title: '法务与诉讼',
    desc: '诉讼仲裁案件、外聘律师与律所、法律咨询、知识产权、法律风险与费用一体化管理。'
  },
  audit: {
    kicker: 'INTERNAL CONTROL & AUDIT',
    title: '内控与审计',
    desc: '风险矩阵、内控流程与关键控制点、审计计划与项目、底稿、整改跟踪与举报调查闭环。'
  }
}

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
  (Array.isArray(props.permissions) ? props.permissions : []).filter(Boolean)
)

const mockEnabled = ref(
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled(Boolean(props.token))
)

const personaLocked = basePermissions.value.some(item => item.startsWith('grc:'))
const personaKey = ref(
  personaLocked ? personaByPermissions(basePermissions.value).key : mockEnabled.value ? 'admin' : ''
)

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

const client = computed(() =>
  createApi({
    token: props.token,
    apiBase: props.apiBase,
    mock: mockEnabled.value
  })
)

provide('grc', {
  get client() {
    return client.value
  },
  permissionSet,
  showToast,
  userName: props.userName || '当前用户'
})

const navGroups = computed(() => {
  const allowed = new Set(TABS.filter(tab => permissionSet.value.has(tab.permission)).map(tab => tab.key))
  return NAV_GROUPS.map(group => ({
    ...group,
    tabs: group.tabs.filter(tab => allowed.has(tab.key))
  })).filter(group => group.tabs.length)
})

const allowedTabs = computed(() => navGroups.value.flatMap(group => group.tabs.map(tab => tab.key)))

const initialTab = readParam('tab')
const activeTab = ref(
  allowedTabs.value.includes(initialTab) ? initialTab : (allowedTabs.value[0] || 'dashboard')
)
const workspaceKey = ref(0)

const meta = reactive({
  types: [],
  departments: [],
  owners: [],
  parties: [],
  templates: [],
  clauses: []
})

const overview = reactive({ data: null, loading: false, error: '' })

const contracts = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  summary: null,
  filters: {
    keyword: '',
    type: 'ALL',
    status: 'ALL',
    counterpartyId: '',
    owner: '',
    expireFrom: '',
    expireTo: ''
  }
})

const detail = reactive({ id: '', contract: null, loading: false, error: '' })

const library = reactive({ templates: [], clauses: [], loading: false, error: '' })
const parties = reactive({ items: [], loading: false, error: '' })
const reminders = reactive({ items: [], days: 30, loading: false, error: '' })

const formDialog = reactive({ open: false, contract: null, template: null })
const actionDialog = reactive({ open: false, action: '' })

const toast = ref('')
let toastTimer = null

const currentPage = computed(() => PAGE_META[activeTab.value] || PAGE_META.dashboard)
const showPageHead = computed(() => !(activeTab.value === 'contracts' && detail.id))

const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  return mockEnabled.value && personaKey.value ? `${findPersona(personaKey.value).label}视图` : ''
})

const canWrite = computed(() => permissionSet.value.has(GRC_PERMISSIONS.CONTRACT_WRITE))

function can(permission) {
  return permissionSet.value.has(permission)
}

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

function setTab(key) {
  if (!allowedTabs.value.includes(key)) {
    return
  }
  activeTab.value = key
  if (key !== 'contracts') {
    detail.id = ''
    detail.contract = null
  }
}

async function loadMeta() {
  try {
    const data = await client.value.metaOptions()
    const [templates, clauses, partyList] = await Promise.all([
      client.value.templates().catch(() => data?.templates || []),
      client.value.clauses().catch(() => data?.clauses || []),
      client.value.parties().catch(() => data?.parties || [])
    ])
    meta.types = data?.types || []
    meta.departments = data?.departments || []
    meta.owners = data?.owners?.length
      ? data.owners
      : props.userName
        ? [{ id: '', name: props.userName, department: '' }]
        : []
    meta.parties = data?.parties?.length ? data.parties : partyList || []
    meta.templates = templates?.length ? templates : data?.templates || []
    meta.clauses = clauses?.length ? clauses : data?.clauses || []
    library.templates = meta.templates
    library.clauses = meta.clauses
    if (!parties.items.length) {
      parties.items = meta.parties
    }
  } catch (e) {
    library.error = e.message || '合同基础数据加载失败'
    parties.error = e.message || '相对方数据加载失败'
  }
}

async function loadOverview() {
  overview.loading = true
  overview.error = ''
  try {
    overview.data = await client.value.overview()
  } catch (e) {
    overview.data = null
    overview.error = e.message || '合同看板加载失败'
  } finally {
    overview.loading = false
  }
}

async function loadContracts(page = contracts.page) {
  contracts.loading = true
  contracts.error = ''
  try {
    const data = await client.value.contracts({
      ...contracts.filters,
      page,
      size: contracts.size
    })
    contracts.items = data?.items || []
    contracts.total = data?.total || 0
    contracts.page = data?.page || page
    contracts.summary = data?.summary || null
  } catch (e) {
    contracts.error = e.message || '合同列表加载失败'
  } finally {
    contracts.loading = false
  }
}

async function loadDetail(id) {
  detail.id = id
  detail.loading = true
  detail.error = ''
  try {
    detail.contract = await client.value.contract(id)
  } catch (e) {
    detail.contract = null
    detail.error = e.message || '合同详情加载失败'
  } finally {
    detail.loading = false
  }
}

async function loadLibrary() {
  library.loading = true
  library.error = ''
  try {
    const [templates, clauses] = await Promise.all([
      client.value.templates(),
      client.value.clauses()
    ])
    library.templates = templates
    library.clauses = clauses
  } catch (e) {
    library.error = e.message || '模板与条款库加载失败'
  } finally {
    library.loading = false
  }
}

async function loadParties() {
  parties.loading = true
  parties.error = ''
  try {
    parties.items = await client.value.parties()
  } catch (e) {
    parties.error = e.message || '相对方加载失败'
  } finally {
    parties.loading = false
  }
}

async function loadReminders(days = reminders.days) {
  reminders.days = days
  reminders.loading = true
  reminders.error = ''
  try {
    reminders.items = await client.value.reminders(days)
  } catch (e) {
    reminders.items = []
    reminders.error = e.message || '到期提醒加载失败'
  } finally {
    reminders.loading = false
  }
}

async function scanReminders() {
  reminders.loading = true
  reminders.error = ''
  try {
    await client.value.scanReminders(reminders.days)
    await loadReminders(reminders.days)
    showToast('已完成到期提醒扫描')
  } catch (e) {
    reminders.loading = false
    reminders.error = e.message || '到期提醒扫描失败'
  }
}

function refreshCurrent() {
  if (activeTab.value === 'dashboard') {
    loadOverview()
  } else if (activeTab.value === 'contracts') {
    if (detail.id) {
      loadDetail(detail.id)
    } else {
      loadContracts(contracts.page)
    }
  } else if (activeTab.value === 'reminders') {
    loadReminders(reminders.days)
  } else if (activeTab.value === 'templates') {
    loadLibrary()
  } else if (activeTab.value === 'parties') {
    loadParties()
  } else if (activeTab.value === 'legal' || activeTab.value === 'audit') {
    workspaceKey.value += 1
  }
}

function refreshAll() {
  loadMeta()
  loadOverview()
  refreshCurrent()
}

function switchTab(key) {
  setTab(key)
  if (key === 'dashboard' && !overview.data) {
    loadOverview()
  }
  if (key === 'contracts') {
    loadContracts(1)
  }
  if (key === 'reminders') {
    loadReminders(reminders.days)
  }
  if (key === 'templates') {
    loadLibrary()
  }
  if (key === 'parties') {
    loadParties()
  }
}

function searchContracts(filters) {
  contracts.filters = { ...filters }
  loadContracts(1)
}

function resetContracts() {
  contracts.filters = {
    keyword: '',
    type: 'ALL',
    status: 'ALL',
    counterpartyId: '',
    owner: '',
    expireFrom: '',
    expireTo: ''
  }
  loadContracts(1)
}

function openContract(id) {
  activeTab.value = 'contracts'
  loadDetail(id)
}

function backToContracts() {
  detail.id = ''
  detail.contract = null
  detail.error = ''
  loadContracts(contracts.page)
}

function openCreate(template = null) {
  formDialog.contract = null
  formDialog.template = template
  formDialog.open = true
}

function openEdit() {
  formDialog.contract = detail.contract
  formDialog.template = null
  formDialog.open = true
}

async function submitForm(payload) {
  if (formDialog.contract?.id) {
    return client.value.updateContract(formDialog.contract.id, payload)
  }
  return client.value.createContract(payload)
}

function onFormSubmitted(contract) {
  const editing = Boolean(formDialog.contract)
  formDialog.open = false
  formDialog.contract = null
  formDialog.template = null
  showToast(editing ? '合同信息已更新' : `合同已保存为草稿：${contract?.contractNo || ''}`.trim())
  loadOverview()
  loadContracts(1)
  if (contract?.id) {
    openContract(contract.id)
  }
}

function openAction(action) {
  if (!detail.contract) {
    return
  }
  actionDialog.action = action
  actionDialog.open = true
}

async function submitAction(action, payload) {
  return client.value.contractAction(detail.contract.id, action, {
    ...payload,
    currentAmount: detail.contract.amount
  })
}

function onActionSubmitted() {
  actionDialog.open = false
  showToast('合同操作已提交，状态与生命周期时间线已更新')
  loadDetail(detail.id)
  loadContracts(contracts.page)
  loadOverview()
  loadReminders(reminders.days)
}

function onApplyTemplate(template) {
  openCreate(template)
}

function changeReminderWindow(days) {
  loadReminders(days)
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  contracts.filters = {
    keyword: '',
    type: 'ALL',
    status: 'ALL',
    counterpartyId: '',
    owner: '',
    expireFrom: '',
    expireTo: ''
  }
  detail.id = ''
  detail.contract = null
  if (!allowedTabs.value.includes(activeTab.value)) {
    activeTab.value = allowedTabs.value[0] || 'dashboard'
  }
  refreshCurrent()
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function resetState() {
  overview.data = null
  overview.error = ''
  contracts.items = []
  contracts.total = 0
  contracts.page = 1
  contracts.error = ''
  contracts.summary = null
  detail.id = ''
  detail.contract = null
  detail.error = ''
  library.templates = []
  library.clauses = []
  library.error = ''
  parties.items = []
  parties.error = ''
  reminders.items = []
  reminders.error = ''
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  resetState()
  loadMeta()
  loadOverview()
  refreshCurrent()
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/grc/**，请确认网关与合同服务已就绪'
  )
}

onMounted(async () => {
  if (denied.value) {
    return
  }
  await loadMeta()
  loadOverview()
  if (activeTab.value === 'contracts') {
    loadContracts(1)
    const deepLink = readParam('contract')
    if (deepLink) {
      loadDetail(deepLink)
    }
  }
  if (activeTab.value === 'reminders') {
    loadReminders(reminders.days)
  }
  if (activeTab.value === 'templates') {
    loadLibrary()
  }
  if (activeTab.value === 'parties') {
    loadParties()
  }
})

onBeforeUnmount(() => {
  clearTimeout(toastTimer)
})
</script>

<template>
  <div class="grc-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'admin'"
      :view-label="viewLabel"
      :show-persona="mockEnabled && !denied"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
    />

    <div v-if="denied" class="grc-main">
      <div class="grc-card grc-denied">
        <h3>无治理、风险与合规访问权限</h3>
        <p class="grc-muted">
          当前账号缺少 <code>grc:read</code>、<code>grc:legal:read</code> 或
          <code>grc:audit:read</code> 权限，无法查看合同、法务与诉讼、内控与审计数据。
          请联系租户管理员在角色中授予对应读取权限；编制类动作还需要
          <code>grc:legal:write</code> 或 <code>grc:audit:write</code>，案件结案需要
          <code>grc:legal:close</code>，审计批准、启动结项、底稿复核、整改验证与调查结案需要
          <code>grc:audit:execute</code>。
        </p>
        <button class="grc-btn primary" type="button" style="margin-top: 16px;" @click="refreshAll">
          重新检查权限
        </button>
      </div>
    </div>

    <div v-else class="grc-shell">
      <aside class="grc-side" aria-label="治理、风险与合规导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div v-for="group in navGroups" :key="group.key" class="grc-nav-group">
          <span class="grc-nav-label">{{ group.label }}</span>
          <button
            v-for="tab in group.tabs"
            :key="tab.key"
            class="grc-nav-item"
            :class="{ active: activeTab === tab.key }"
            type="button"
            @click="switchTab(tab.key)"
          >
            <span class="grc-nav-icon" aria-hidden="true">{{ tab.icon }}</span>
            {{ tab.label }}
          </button>
        </div>
        <div class="grc-side-foot">
          <strong>治理、风险与合规 · 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          到期提醒 {{ reminders.days }} 天 · 权限 {{ effectivePermissions.length }} 项<br />
          合同 / 法务与诉讼 / 内控与审计统一入口
        </div>
      </aside>

      <main class="grc-main">
        <header v-if="showPageHead" class="grc-page-head">
          <div>
            <div class="grc-page-title">
              <span class="grc-kicker">{{ currentPage.kicker }}</span>
              <h1>{{ currentPage.title }}</h1>
            </div>
            <p class="grc-page-desc">{{ currentPage.desc }}</p>
          </div>
          <div class="grc-page-actions">
            <span class="grc-muted" style="font-size: 11.5px;">GRC 档案 {{ today() }} · 租户级隔离</span>
            <button
              v-if="canWrite && ['contracts', 'templates', 'dashboard'].includes(activeTab)"
              class="grc-btn small primary"
              type="button"
              @click="openCreate()"
            >
              起草合同
            </button>
            <button class="grc-btn small" type="button" @click="refreshAll">刷新</button>
          </div>
        </header>

        <DashboardView
          v-if="activeTab === 'dashboard'"
          :overview="overview.data"
          :loading="overview.loading"
          :error="overview.error"
          @retry="loadOverview"
          @navigate="switchTab"
          @open-contract="openContract"
          @create="openCreate()"
        />

        <template v-else-if="activeTab === 'contracts'">
          <ContractDetail
            v-if="detail.id"
            :contract="detail.contract"
            :loading="detail.loading"
            :error="detail.error"
            :can="can"
            @back="backToContracts"
            @retry="loadDetail(detail.id)"
            @action="openAction"
            @edit="openEdit"
          />
          <ContractListView
            v-else
            :items="contracts.items"
            :total="contracts.total"
            :page="contracts.page"
            :size="contracts.size"
            :loading="contracts.loading"
            :error="contracts.error"
            :filters="contracts.filters"
            :counterparties="meta.parties"
            :summary="contracts.summary"
            :can-write="canWrite"
            @search="searchContracts"
            @reset="resetContracts"
            @page-change="loadContracts"
            @view="openContract"
            @create="openCreate()"
            @retry="loadContracts(contracts.page)"
          />
        </template>

        <ReminderView
          v-else-if="activeTab === 'reminders'"
          :reminders="reminders.items"
          :loading="reminders.loading"
          :error="reminders.error"
          :days="reminders.days"
          :can-write="canWrite && !mockEnabled"
          @retry="loadReminders(reminders.days)"
          @scan="scanReminders"
          @change-window="changeReminderWindow"
          @open-contract="openContract"
        />

        <TemplateLibraryView
          v-else-if="activeTab === 'templates'"
          :templates="library.templates"
          :clauses="library.clauses"
          :loading="library.loading"
          :error="library.error"
          :can-write="canWrite"
          @retry="loadLibrary"
          @apply-template="onApplyTemplate"
          @create="openCreate()"
        />

        <PartyView
          v-else-if="activeTab === 'parties'"
          :parties="parties.items"
          :loading="parties.loading"
          :error="parties.error"
          @retry="loadParties"
        />

        <LegalWorkspace
          v-else-if="activeTab === 'legal'"
          :key="`legal-${workspaceKey}-${mockEnabled}`"
          :permission-set="permissionSet"
        />

        <AuditWorkspace
          v-else-if="activeTab === 'audit'"
          :key="`audit-${workspaceKey}-${mockEnabled}`"
          :permission-set="permissionSet"
        />
      </main>
    </div>

    <ContractFormDialog
      v-if="formDialog.open"
      :contract="formDialog.contract"
      :template="formDialog.template"
      :templates="meta.templates"
      :clauses="meta.clauses"
      :parties="meta.parties"
      :owners="meta.owners"
      :departments="meta.departments"
      :submit-handler="submitForm"
      @close="formDialog.open = false"
      @submitted="onFormSubmitted"
    />

    <ContractActionDialog
      v-if="actionDialog.open && detail.contract"
      :action="actionDialog.action"
      :contract="detail.contract"
      :submit-handler="submitAction"
      @close="actionDialog.open = false"
      @submitted="onActionSubmitted"
    />

    <div v-if="toast" class="grc-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
