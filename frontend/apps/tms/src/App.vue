<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onMounted, provide, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import OrderModule from './components/OrderModule.vue'
import DispatchModule from './components/DispatchModule.vue'
import TrackingModule from './components/TrackingModule.vue'
import FreightModule from './components/FreightModule.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import { MODULES, MODULE_MAP, PERSONAS, TMS_PERMISSIONS } from './constants'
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
  initialSub: { type: String, default: '' }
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

const personaLocked = Boolean(props.token) && basePermissions.value.some(item =>
  item.startsWith('scm:tms:') || item.startsWith('scm:freight:'))
const personaKey = ref(
  personaLocked
    ? personaByPermissions(basePermissions.value).key
    : mockEnabled.value ? 'dispatcher' : '')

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
  sites: [],
  customers: [],
  carriers: [],
  lanes: [],
  vehicles: [],
  drivers: [],
  shifts: [],
  loading: false,
  error: ''
})

const overview = reactive({
  draft: 0,
  submitted: 0,
  confirmed: 0,
  inTransit: 0,
  openAlerts: 0,
  activeDispatches: 0,
  draftCalcs: 0,
  pendingRecons: 0
})
const overviewLoading = ref(false)

const navGroups = computed(() => MODULES.map(module => ({
  ...module,
  tabs: module.tabs.filter(tab => permissionSet.value.has(tab.permission))
})).filter(module => permissionSet.value.has(module.permission) && module.tabs.length))

const allowedModules = computed(() => navGroups.value.map(module => module.key))

const requestedTab = (props.initialTab || readParam('tab') || '').trim()
const tv = readParam('tv')
const initialTabKey = requestedTab === 'tms' && tv ? tv : requestedTab
const activeModule = ref(
  allowedModules.value.includes(initialTabKey) ? initialTabKey : (allowedModules.value[0] || 'order'))

const activeSubs = reactive({
  order: 'orders',
  dispatch: 'pool',
  tracking: 'monitor',
  freight: 'calcs'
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

const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 4200)
}

const can = permission => permissionSet.value.has(permission)

function go(module, sub = '') {
  if (!allowedModules.value.includes(module)) {
    return
  }
  activeModule.value = module
  if (sub) {
    const target = MODULE_MAP[module]
    if (target?.tabs.some(tab => tab.key === sub && permissionSet.value.has(tab.permission))) {
      activeSubs[module] = sub
    }
  }
}

async function loadMeta() {
  meta.loading = true
  meta.error = ''
  try {
    const data = await client.value.meta()
    meta.sites = data?.sites || []
    meta.customers = data?.customers || []
    meta.carriers = data?.carriers || []
    meta.lanes = data?.lanes || []
    meta.vehicles = data?.vehicles || []
    meta.drivers = data?.drivers || []
    meta.shifts = data?.shifts || []
  } catch (error) {
    meta.sites = []
    meta.customers = []
    meta.carriers = []
    meta.lanes = []
    meta.vehicles = []
    meta.drivers = []
    meta.shifts = []
    meta.error = error?.message || '主数据加载失败'
  } finally {
    meta.loading = false
  }
}

async function refreshOverview() {
  overviewLoading.value = true
  try {
    const data = await client.value.overview()
    Object.assign(overview, data)
  } catch {
    // 概览失败不阻塞主工作区
  } finally {
    overviewLoading.value = false
  }
}

async function refreshAll() {
  moduleKey.value += 1
  await Promise.all([loadMeta(), refreshOverview()])
  showToast('已刷新控制塔数据')
}

async function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  if (!mockEnabled.value) {
    personaKey.value = ''
  } else if (!personaKey.value) {
    personaKey.value = 'dispatcher'
  }
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'order'
  }
  await refreshAll()
  showToast(mockEnabled.value
    ? '已切换到演示数据（独立演示，不写入后端）'
    : '已切换到真实接口 /api/scm/tms/** 与 /api/scm/freight/**')
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'order'
  }
  moduleKey.value += 1
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function retryPermissions() {
  loadMeta()
  refreshOverview()
  moduleKey.value += 1
  showToast('已重新检查权限与主数据')
}

const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  return mockEnabled.value && personaKey.value ? `${findPersona(personaKey.value).label}视图` : ''
})

const footerPermissions = computed(() => [
  TMS_PERMISSIONS.TMS_READ,
  TMS_PERMISSIONS.ORDER_WRITE,
  TMS_PERMISSIONS.DISPATCH_WRITE,
  TMS_PERMISSIONS.TRACK_READ,
  TMS_PERMISSIONS.FREIGHT_READ
].filter(item => permissionSet.value.has(item)).length)

provide('tms', {
  client,
  can,
  showToast,
  userName: props.userName || '当前用户',
  meta,
  reloadMeta: loadMeta,
  refreshOverview,
  go
})

watch(() => props.permissions, () => {
  if (mockEnabled.value) {
    return
  }
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'order'
  }
})

onMounted(async () => {
  await loadMeta()
  await refreshOverview()
})
</script>

<template>
  <div class="tms-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'dispatcher'"
      :view-label="viewLabel"
      :show-persona="mockEnabled && !denied"
      :overview="overview"
      :loading="overviewLoading"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
      @refresh="refreshAll"
    />

    <div v-if="denied" class="tms-main tms-main-single">
      <div class="tms-card tms-denied">
        <span class="tms-denied-mark">无</span>
        <h2>无物流运输工作台权限</h2>
        <p>
          当前账号缺少 <code>scm:tms:*</code> / <code>scm:freight:*</code> 权限，
          无法查看运输订单、调度派车、轨迹温控与计费对账数据。请联系租户管理员授予
          <code>scm:tms:read</code>、<code>scm:tms:track:read</code> 或 <code>scm:freight:read</code>。
        </p>
        <button class="tms-btn primary" type="button" @click="retryPermissions">重新检查权限</button>
      </div>
    </div>

    <div v-else class="tms-shell">
      <aside class="tms-side" aria-label="物流工作台导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div class="tms-side-head">
          <span>WORKBENCH</span>
          <em>{{ today() }}</em>
        </div>
        <div v-for="module in navGroups" :key="module.key" class="tms-nav-group">
          <button
            class="tms-nav-module"
            :class="{ active: activeModule === module.key }"
            type="button"
            @click="go(module.key)"
          >
            <span class="tms-nav-icon" aria-hidden="true">{{ module.icon }}</span>
            <span class="tms-nav-text">
              <strong>{{ module.label }}</strong>
              <em>{{ module.kicker }}</em>
            </span>
          </button>
          <div v-if="activeModule === module.key" class="tms-nav-sub">
            <button
              v-for="tab in module.tabs"
              :key="tab.key"
              class="tms-nav-item"
              :class="{ active: activeSub === tab.key }"
              type="button"
              @click="activeSub = tab.key"
            >
              <i aria-hidden="true"></i>{{ tab.label }}
            </button>
          </div>
        </div>

        <div class="tms-side-foot">
          <div class="tms-side-meta">
            <span>租户</span>
            <strong>{{ tenantName || '—' }}</strong>
          </div>
          <div class="tms-side-meta">
            <span>主数据</span>
            <strong>{{ meta.sites.length }} 网点 · {{ meta.carriers.length }} 承运商 · {{ meta.lanes.length }} 线路</strong>
          </div>
          <div class="tms-side-meta">
            <span>权限</span>
            <strong>{{ footerPermissions }} / 10 项关键权限</strong>
          </div>
          <p class="tms-side-note">
            运单唯一 SoR 为 SCM-04，TMS 仅保存 shipmentId / shipmentNo 引用。
          </p>
        </div>
      </aside>

      <main class="tms-main">
        <header class="tms-page-head">
          <div>
            <div class="tms-page-title">
              <span class="tms-kicker">{{ currentModule.kicker }}</span>
              <h1>{{ currentModule.label }}</h1>
              <span class="tms-page-sub">{{ currentTabMeta?.label }}</span>
            </div>
            <p class="tms-page-desc">{{ currentModule.desc }}</p>
          </div>
          <div class="tms-page-actions">
            <span class="tms-muted">{{ meta.loading ? '主数据加载中…' : `${meta.sites.length} 个网点在线` }}</span>
            <button class="tms-btn small" type="button" @click="refreshAll">刷新数据</button>
          </div>
        </header>

        <p v-if="meta.error" class="tms-alert-line">
          主数据接口不可用：{{ meta.error }}。当前仅展示可推导数据，请确认 SCM 主数据服务。
        </p>

        <OrderModule
          v-if="activeModule === 'order'"
          :key="`order-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
        />
        <DispatchModule
          v-else-if="activeModule === 'dispatch'"
          :key="`dispatch-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
        />
        <TrackingModule
          v-else-if="activeModule === 'tracking'"
          :key="`tracking-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
        />
        <FreightModule
          v-else
          :key="`freight-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
        />

        <footer class="tms-app-foot">
          <span>
            权限口径：<code>scm:tms:read</code> · <code>scm:tms:order:write</code> ·
            <code>scm:tms:dispatch:write</code> · <code>scm:tms:track:read</code> ·
            <code>scm:freight:*</code>
          </span>
          <span>
            数据模式：{{ mockEnabled ? '演示数据（可切真实接口）' : '真实接口 /api/scm/**' }}
          </span>
        </footer>
      </main>
    </div>

    <div v-if="toast" class="tms-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
