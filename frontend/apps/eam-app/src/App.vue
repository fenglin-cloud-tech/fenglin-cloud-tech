<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import AppHeader from './components/AppHeader.vue'
import OverviewView from './components/OverviewView.vue'
import AssetListView from './components/AssetListView.vue'
import AssetDetail from './components/AssetDetail.vue'
import AssetFormDialog from './components/AssetFormDialog.vue'
import AssetActionDialog from './components/AssetActionDialog.vue'
import DepreciationView from './components/DepreciationView.vue'
import InventoryView from './components/InventoryView.vue'
import InventoryPlanDialog from './components/InventoryPlanDialog.vue'
import InventoryTaskDialog from './components/InventoryTaskDialog.vue'
import MasterDataView from './components/MasterDataView.vue'
import FacilityView from './components/facility/FacilityView.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import {
  EAM_PERMISSIONS,
  NAV_GROUPS,
  PERSONAS,
  TABS
} from './constants'
import {
  createPermissionSet,
  depreciationRunState,
  findPersona,
  inventoryWriteState,
  personaByPermissions,
  resolveViewMode
} from './permissions'
import { currentPeriod, today } from './format'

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
  overview: {
    kicker: 'ASSET OVERVIEW',
    title: '资产总览',
    desc: '在册资产、原值净值、本月折旧与分类结构，一屏掌握固定资产全貌。'
  },
  assets: {
    kicker: 'ASSET LEDGER',
    title: '资产台账',
    desc: '按分类、部门、地点、状态与关键词检索固定资产，进入卡片办理领用、调拨、借用、维修与报废。'
  },
  depreciation: {
    kicker: 'DEPRECIATION',
    title: '折旧计提',
    desc: '按月测算本期折旧、预览计提结果并执行过账，历史批次可追溯至单项资产。'
  },
  inventory: {
    kicker: 'INVENTORY',
    title: '资产盘点',
    desc: '按范围下发盘点计划，录入实盘结果，处理盘盈、盘亏与位置不符差异。'
  },
  facility: {
    kicker: 'FACILITY & SPACE',
    title: '设施与空间',
    desc: '楼宇楼层房间与工位占用、工位分配、会议室预约与冲突提示、门禁通行、访客放行、能耗分摊与物业工单。'
  },
  master: {
    kicker: 'MASTER DATA',
    title: '分类与地点',
    desc: '维护资产分类折旧政策与存放地点，作为台账、折旧与盘点的基础主数据。'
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

const personaLocked = basePermissions.value.some(item => item.startsWith('eam:'))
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
  allowedTabs.value.includes(initialTab) ? initialTab : (allowedTabs.value[0] || 'overview')
)

const meta = reactive({
  currentPeriod: currentPeriod(),
  categories: [],
  locations: [],
  departments: [],
  statuses: [],
  methods: []
})

const overview = reactive({ data: null, loading: false, error: '' })

const assets = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  summary: null,
  filters: { keyword: '', categoryId: '', departmentId: '', locationId: '', status: 'ALL' }
})

const detail = reactive({ id: '', asset: null, loading: false, error: '' })

const depreciation = reactive({
  period: readParam('period') || currentPeriod(),
  preview: null,
  runs: [],
  runDetail: null,
  loading: false,
  runsLoading: false,
  error: '',
  runsError: '',
  running: false
})

const inventory = reactive({
  plans: [],
  selectedId: '',
  plan: null,
  loading: false,
  error: '',
  planLoading: false,
  planError: ''
})

const master = reactive({ categories: [], locations: [], loading: false, error: '' })

const purchaseOpen = ref(false)
const actionDialog = reactive({ open: false, key: '' })
const planDialogOpen = ref(false)
const taskDialog = reactive({ open: false, mode: 'check', task: null })

const toast = ref('')
// 设施与空间子应用自持数据加载，通过计数触发重新拉取
const facilityTick = ref(0)
let toastTimer = null

const currentPage = computed(() => PAGE_META[activeTab.value] || PAGE_META.overview)
const showPageHead = computed(() => !(activeTab.value === 'assets' && detail.id))

const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  return mockEnabled.value && personaKey.value ? `${findPersona(personaKey.value).label}视图` : ''
})

const canWriteAsset = computed(() => permissionSet.value.has(EAM_PERMISSIONS.ASSET_WRITE))
const canRunDepreciation = computed(() => permissionSet.value.has(EAM_PERMISSIONS.DEPRECIATION_RUN))
const canWriteInventory = computed(() => permissionSet.value.has(EAM_PERMISSIONS.INVENTORY_WRITE))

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
  if (key !== 'assets') {
    detail.id = ''
    detail.asset = null
  }
}

async function loadMeta() {
  try {
    const [data, categories] = await Promise.all([
      client.value.metaOptions(),
      client.value.categories()
    ])
    meta.currentPeriod = data?.currentPeriod || currentPeriod()
    // 分类下拉需要折旧政策（年限/残值率），优先取分类主数据接口，元数据接口作为兜底
    meta.categories = categories.length ? categories : data?.categories || []
    meta.locations = data?.locations || []
    meta.departments = data?.departments || []
    meta.statuses = data?.statuses || []
    meta.methods = data?.methods || []
    master.categories = meta.categories
    master.locations = meta.locations
  } catch (e) {
    master.error = e.message || '基础数据加载失败'
  }
}

async function loadOverview() {
  overview.loading = true
  overview.error = ''
  try {
    overview.data = await client.value.overview(meta.currentPeriod)
  } catch (e) {
    overview.data = null
    overview.error = e.message || '资产总览加载失败'
  } finally {
    overview.loading = false
  }
}

async function loadAssets(page = assets.page) {
  assets.loading = true
  assets.error = ''
  try {
    const data = await client.value.assets({
      ...assets.filters,
      page,
      size: assets.size
    })
    assets.items = data?.items || []
    assets.total = data?.total || 0
    assets.page = data?.page || page
    assets.summary = data?.summary || null
  } catch (e) {
    assets.error = e.message || '资产台账加载失败'
  } finally {
    assets.loading = false
  }
}

async function loadDetail(id) {
  detail.id = id
  detail.loading = true
  detail.error = ''
  try {
    const [asset, schedule] = await Promise.all([
      client.value.asset(id),
      client.value.depreciationDetails({ assetId: id, size: 6 }).catch(() => [])
    ])
    detail.asset = asset ? { ...asset, depreciationSchedule: schedule } : null
  } catch (e) {
    detail.asset = null
    detail.error = e.message || '资产详情加载失败'
  } finally {
    detail.loading = false
  }
}

async function loadDepreciation(period = depreciation.period) {
  depreciation.period = period
  depreciation.loading = true
  depreciation.runsLoading = true
  depreciation.error = ''
  depreciation.runsError = ''
  try {
    depreciation.preview = await client.value.depreciationPreview(period)
  } catch (e) {
    depreciation.preview = null
    depreciation.error = e.message || '折旧预览加载失败'
  } finally {
    depreciation.loading = false
  }
  try {
    depreciation.runs = await client.value.depreciations()
  } catch (e) {
    depreciation.runs = []
    depreciation.runsError = e.message || '计提批次加载失败'
  } finally {
    depreciation.runsLoading = false
  }
  // 契约的折旧预览不返回已计提标记，按同期间批次是否存在判定
  if (depreciation.preview) {
    depreciation.preview.alreadyRun =
      depreciation.preview.alreadyRun ||
      depreciation.runs.some(run => run.period === depreciation.preview.period)
    depreciation.preview.items = decorateCategory(depreciation.preview.items)
  }
}

// 折旧明细行只带分类编码，按分类主数据补中文名
function decorateCategory(lines = []) {
  return lines.map(line => {
    const category = meta.categories.find(item => item.code && item.code === line.categoryName)
    return category ? { ...line, categoryName: category.name } : line
  })
}

async function loadInventories(selectId = '') {
  inventory.loading = true
  inventory.error = ''
  try {
    inventory.plans = await client.value.inventories()
    const target = inventory.plans.find(item => item.id === selectId) || inventory.plans[0]
    inventory.selectedId = target?.id || ''
    if (target) {
      await loadPlan(target.id)
    } else {
      inventory.plan = null
    }
  } catch (e) {
    inventory.plans = []
    inventory.plan = null
    inventory.error = e.message || '盘点计划加载失败'
  } finally {
    inventory.loading = false
  }
}

async function loadPlan(id) {
  if (!id) {
    inventory.plan = null
    return
  }
  inventory.selectedId = id
  inventory.planLoading = true
  inventory.planError = ''
  try {
    inventory.plan = await client.value.inventoryPlan(id)
  } catch (e) {
    inventory.plan = null
    inventory.planError = e.message || '盘点任务加载失败'
  } finally {
    inventory.planLoading = false
  }
}

async function loadMaster() {
  master.loading = true
  master.error = ''
  try {
    const [categories, locations] = await Promise.all([
      client.value.categories(),
      client.value.locations()
    ])
    master.categories = categories
    master.locations = locations
  } catch (e) {
    master.error = e.message || '分类与地点加载失败'
  } finally {
    master.loading = false
  }
}

const depreciationState = computed(() =>
  depreciationRunState({
    can,
    periodStatus: 'OPEN',
    alreadyRun: Boolean(depreciation.preview?.alreadyRun)
  })
)

const inventoryState = computed(() =>
  inventoryWriteState({
    can,
    planStatus: inventory.plan?.status || 'DRAFT'
  })
)

function refreshCurrent() {
  if (activeTab.value === 'overview') {
    loadOverview()
  } else if (activeTab.value === 'assets') {
    loadAssets(assets.page)
  } else if (activeTab.value === 'depreciation') {
    loadDepreciation(depreciation.period)
  } else if (activeTab.value === 'inventory') {
    loadInventories(inventory.selectedId)
  } else if (activeTab.value === 'master') {
    loadMaster()
  } else if (activeTab.value === 'facility') {
    facilityTick.value += 1
  }
}

function refreshAll() {
  loadMeta()
  overview.data = null
  loadOverview()
  refreshCurrent()
}

function switchTab(key) {
  setTab(key)
  if (key === 'overview' && !overview.data) {
    loadOverview()
  }
  if (key === 'assets') {
    loadAssets(1)
  }
  if (key === 'depreciation') {
    loadDepreciation(depreciation.period)
  }
  if (key === 'inventory') {
    loadInventories(inventory.selectedId)
  }
  if (key === 'master') {
    loadMaster()
  }
}

function searchAssets(filters) {
  assets.filters = { ...filters }
  loadAssets(1)
}

function resetAssets() {
  assets.filters = { keyword: '', categoryId: '', departmentId: '', locationId: '', status: 'ALL' }
  loadAssets(1)
}

function openAsset(id) {
  activeTab.value = 'assets'
  loadDetail(id)
}

function backToAssets() {
  detail.id = ''
  detail.asset = null
  detail.error = ''
  loadAssets(assets.page)
}

async function submitPurchase(payload) {
  return client.value.createAsset(payload)
}

function onPurchased(asset) {
  purchaseOpen.value = false
  showToast(`已完成购置登记：${asset?.assetNo || ''} ${asset?.name || ''}`.trim())
  loadMeta()
  loadAssets(1)
  loadOverview()
  if (asset?.id) {
    openAsset(asset.id)
  }
}

function openAction(key) {
  if (!detail.asset) {
    return
  }
  actionDialog.key = key
  actionDialog.open = true
}

async function submitAction(action, payload) {
  const department = meta.departments.find(item => item.id === payload?.departmentId)
  return client.value.assetAction(detail.asset.id, action, {
    ...payload,
    departmentName: payload?.departmentName || department?.name || ''
  })
}

function onActionSubmitted(asset) {
  actionDialog.open = false
  detail.asset = asset
  showToast('业务办理已提交，资产状态与时间线已更新')
  // 动作接口只返回资产快照，重新拉取详情以刷新时间线与折旧明细
  loadDetail(detail.id)
  loadAssets(assets.page)
  loadOverview()
}

function changeDepreciationPeriod(period) {
  if (!period) {
    return
  }
  loadDepreciation(period)
}

async function runDepreciation() {
  if (!depreciationState.value.allowed) {
    return
  }
  depreciation.running = true
  try {
    const run = await client.value.runDepreciation(
      depreciation.period,
      `财务共享中心 · ${props.userName || '当前用户'}`
    )
    depreciation.runDetail = run ? { ...run, items: decorateCategory(run.items) } : null
    showToast(`${depreciation.period} 计提完成，共 ${run?.assetCount || 0} 项`)
    await loadDepreciation(depreciation.period)
    loadOverview()
  } catch (e) {
    showToast(e.message || '折旧计提失败')
  } finally {
    depreciation.running = false
  }
}

async function viewRun(id) {
  try {
    const run = await client.value.depreciationDetail(id)
    depreciation.runDetail = run ? { ...run, items: decorateCategory(run.items) } : null
  } catch (e) {
    showToast(e.message || '计提明细加载失败')
  }
}

async function submitInventoryPlan(payload) {
  return client.value.createInventory(payload)
}

async function onPlanCreated(plan) {
  planDialogOpen.value = false
  showToast(`盘点计划已创建：${plan?.code || ''} ${plan?.name || ''}`.trim())
  await loadInventories(plan?.id || '')
}

function selectPlan(id) {
  loadPlan(id)
}

function openTaskDialog(mode, task) {
  taskDialog.mode = mode
  taskDialog.task = task
  taskDialog.open = true
}

function openSurplusDialog() {
  taskDialog.mode = 'surplus'
  taskDialog.task = {
    id: '',
    assetId: '',
    assetNo: '—',
    name: '账外资产',
    result: 'SURPLUS',
    handled: false,
    expectedLocationId: '',
    expectedLocationName: '',
    actualLocationId: '',
    actualLocationName: ''
  }
  taskDialog.open = true
}

async function submitTaskCheck(payload) {
  return client.value.checkInventoryTask(taskDialog.task.id, payload)
}

async function submitTaskHandle(payload) {
  return client.value.handleInventoryDifference(
    inventory.selectedId,
    taskDialog.task.id,
    payload
  )
}

async function submitSurplus(payload) {
  return client.value.registerInventorySurplus(inventory.selectedId, payload)
}

async function startInventory() {
  try {
    inventory.plan = await client.value.startInventory(inventory.selectedId)
    showToast('盘点计划已开始，可录入实盘结果')
    await loadInventories(inventory.selectedId)
  } catch (e) {
    showToast(e.message || '开始盘点失败')
  }
}

async function closeInventory() {
  try {
    inventory.plan = await client.value.closeInventory(inventory.selectedId)
    showToast('盘点计划已结束，差异结果已归档')
    await loadInventories(inventory.selectedId)
    loadOverview()
  } catch (e) {
    showToast(e.message || '结束盘点失败')
  }
}

async function onTaskSubmitted() {
  taskDialog.open = false
  showToast(taskDialog.mode === 'check' ? '盘点结果已保存' : '差异已处理')
  await loadInventories(inventory.selectedId)
  loadOverview()
}

async function saveCategory(id, payload) {
  const saved = id ? await client.value.updateCategory(id, payload) : await client.value.createCategory(payload)
  return saved
}

async function saveLocation(id, payload) {
  const saved = id ? await client.value.updateLocation(id, payload) : await client.value.createLocation(payload)
  return saved
}

async function onMasterSaved(event) {
  showToast(`${event.type === 'category' ? '资产分类' : '存放地点'}已${event.mode === 'edit' ? '更新' : '新增'}`)
  await loadMaster()
  await loadMeta()
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  assets.filters = { keyword: '', categoryId: '', departmentId: '', locationId: '', status: 'ALL' }
  detail.id = ''
  detail.asset = null
  if (!allowedTabs.value.includes(activeTab.value)) {
    activeTab.value = allowedTabs.value[0] || 'overview'
  }
  refreshCurrent()
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function resetState() {
  overview.data = null
  overview.error = ''
  assets.items = []
  assets.total = 0
  assets.page = 1
  assets.error = ''
  assets.summary = null
  detail.id = ''
  detail.asset = null
  detail.error = ''
  depreciation.preview = null
  depreciation.runs = []
  depreciation.runDetail = null
  depreciation.error = ''
  depreciation.runsError = ''
  inventory.plans = []
  inventory.plan = null
  inventory.selectedId = ''
  inventory.error = ''
  master.categories = []
  master.locations = []
  master.error = ''
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  resetState()
  loadMeta()
  refreshCurrent()
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/eam/**，请确认网关已就绪'
  )
}

onMounted(async () => {
  if (denied.value) {
    return
  }
  await loadMeta()
  loadOverview()
  if (activeTab.value === 'assets') {
    loadAssets(1)
    const deepLinkAsset = readParam('asset')
    if (deepLinkAsset) {
      loadDetail(deepLinkAsset)
    }
  }
  if (activeTab.value === 'depreciation') {
    loadDepreciation(depreciation.period)
  }
  if (activeTab.value === 'inventory') {
    loadInventories()
  }
  if (activeTab.value === 'master') {
    loadMaster()
  }
})

onBeforeUnmount(() => {
  clearTimeout(toastTimer)
})
</script>

<template>
  <div class="eam-app">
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

    <div v-if="denied" class="eam-main">
      <div class="eam-card eam-denied">
        <h3>无固定资产访问权限</h3>
        <p class="eam-muted">
          当前账号缺少 <code>eam:read</code> 权限，无法查看资产台账、折旧与盘点数据。请联系租户管理员在角色中授予固定资产权限。
        </p>
        <button class="eam-btn primary" type="button" style="margin-top: 16px;" @click="refreshAll">
          重新检查权限
        </button>
      </div>
    </div>

    <div v-else class="eam-shell">
      <aside class="eam-side" aria-label="固定资产导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div v-for="group in navGroups" :key="group.key" class="eam-nav-group">
          <span class="eam-nav-label">{{ group.label }}</span>
          <button
            v-for="tab in group.tabs"
            :key="tab.key"
            class="eam-nav-item"
            :class="{ active: activeTab === tab.key }"
            type="button"
            @click="switchTab(tab.key)"
          >
            <span class="eam-nav-icon" aria-hidden="true">{{ tab.icon }}</span>
            {{ tab.label }}
          </button>
        </div>
        <div class="eam-side-foot">
          <strong>固定资产 · 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          期间 {{ meta.currentPeriod }} · 权限 {{ effectivePermissions.length }} 项
        </div>
      </aside>

      <main class="eam-main">
        <header v-if="showPageHead" class="eam-page-head">
          <div>
            <div class="eam-page-title">
              <span class="eam-kicker">{{ currentPage.kicker }}</span>
              <h1>{{ currentPage.title }}</h1>
            </div>
            <p class="eam-page-desc">{{ currentPage.desc }}</p>
          </div>
          <div class="eam-page-actions">
            <span class="eam-muted" style="font-size: 11.5px;">会计期间 {{ meta.currentPeriod }} · {{ today() }}</span>
            <button
              v-if="activeTab === 'assets' && canWriteAsset"
              class="eam-btn small primary"
              type="button"
              @click="purchaseOpen = true"
            >
              购置登记
            </button>
            <button
              v-if="activeTab === 'inventory' && canWriteInventory"
              class="eam-btn small primary"
              type="button"
              @click="planDialogOpen = true"
            >
              新建盘点计划
            </button>
            <button class="eam-btn small" type="button" @click="refreshAll">刷新</button>
          </div>
        </header>

        <OverviewView
          v-if="activeTab === 'overview'"
          :overview="overview.data"
          :loading="overview.loading"
          :error="overview.error"
          :period="meta.currentPeriod"
          @retry="loadOverview"
          @open-asset="openAsset"
          @navigate="switchTab"
        />

        <template v-else-if="activeTab === 'assets'">
          <AssetDetail
            v-if="detail.id"
            :asset="detail.asset"
            :loading="detail.loading"
            :error="detail.error"
            :can="can"
            @back="backToAssets"
            @retry="loadDetail(detail.id)"
            @action="openAction"
          />
          <AssetListView
            v-else
            :items="assets.items"
            :total="assets.total"
            :page="assets.page"
            :size="assets.size"
            :loading="assets.loading"
            :error="assets.error"
            :filters="assets.filters"
            :categories="meta.categories"
            :departments="meta.departments"
            :locations="meta.locations"
            :summary="assets.summary"
            :can-write="canWriteAsset"
            @search="searchAssets"
            @reset="resetAssets"
            @page-change="loadAssets"
            @view="openAsset"
            @create="purchaseOpen = true"
            @retry="loadAssets(assets.page)"
          />
        </template>

        <DepreciationView
          v-else-if="activeTab === 'depreciation'"
          :period="depreciation.period"
          :preview="depreciation.preview"
          :runs="depreciation.runs"
          :run-detail="depreciation.runDetail"
          :loading="depreciation.loading"
          :runs-loading="depreciation.runsLoading"
          :error="depreciation.error"
          :runs-error="depreciation.runsError"
          :run-state="depreciationState"
          :running="depreciation.running"
          @change-period="changeDepreciationPeriod"
          @refresh="loadDepreciation(depreciation.period)"
          @run="runDepreciation"
          @view-run="viewRun"
          @close-run-detail="depreciation.runDetail = null"
          @retry="loadDepreciation(depreciation.period)"
        />

        <InventoryView
          v-else-if="activeTab === 'inventory'"
          :plans="inventory.plans"
          :plan="inventory.plan"
          :selected-id="inventory.selectedId"
          :loading="inventory.loading"
          :error="inventory.error"
          :plan-loading="inventory.planLoading"
          :plan-error="inventory.planError"
          :write-state="inventoryState"
          @select="selectPlan"
          @check="openTaskDialog('check', $event)"
          @handle="openTaskDialog('handle', $event)"
          @surplus="openSurplusDialog"
          @start="startInventory"
          @close="closeInventory"
          @retry="loadInventories(inventory.selectedId)"
          @retry-plan="loadPlan(inventory.selectedId)"
        />

        <FacilityView
          v-else-if="activeTab === 'facility'"
          :client="client"
          :can="can"
          :permissions="effectivePermissions"
          :refresh-token="facilityTick"
          :user-name="userName"
          @notify="showToast"
        />

        <MasterDataView
          v-else-if="activeTab === 'master'"
          :categories="master.categories"
          :locations="master.locations"
          :loading="master.loading"
          :error="master.error"
          :can-write="canWriteAsset"
          :save-category="saveCategory"
          :save-location="saveLocation"
          @saved="onMasterSaved"
          @retry="loadMaster"
        />
      </main>
    </div>

    <AssetFormDialog
      v-if="purchaseOpen"
      :categories="meta.categories"
      :locations="meta.locations"
      :departments="meta.departments"
      :submit-handler="submitPurchase"
      @close="purchaseOpen = false"
      @submitted="onPurchased"
    />

    <AssetActionDialog
      v-if="actionDialog.open && detail.asset"
      :action="actionDialog.key"
      :asset="detail.asset"
      :categories="meta.categories"
      :locations="meta.locations"
      :departments="meta.departments"
      :submit-handler="submitAction"
      @close="actionDialog.open = false"
      @submitted="onActionSubmitted"
    />

    <InventoryPlanDialog
      v-if="planDialogOpen"
      :categories="meta.categories"
      :locations="meta.locations"
      :departments="meta.departments"
      :submit-handler="submitInventoryPlan"
      @close="planDialogOpen = false"
      @submitted="onPlanCreated"
    />

    <InventoryTaskDialog
      v-if="taskDialog.open && taskDialog.task"
      :mode="taskDialog.mode"
      :plan="inventory.plan"
      :task="taskDialog.task"
      :categories="meta.categories"
      :locations="meta.locations"
      :departments="meta.departments"
      :submit-handler="
        taskDialog.mode === 'check'
          ? submitTaskCheck
          : taskDialog.mode === 'surplus'
            ? submitSurplus
            : submitTaskHandle
      "
      @close="taskDialog.open = false"
      @submitted="onTaskSubmitted"
    />

    <div v-if="toast" class="eam-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
