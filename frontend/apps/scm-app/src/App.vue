<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onMounted, provide, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import SupplierModule from './components/SupplierModule.vue'
import PurchaseModule from './components/PurchaseModule.vue'
import InventoryModule from './components/InventoryModule.vue'
import LogisticsModule from './components/LogisticsModule.vue'
import ReplenishmentModule from './components/ReplenishmentModule.vue'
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

const personaLocked = basePermissions.value.some(item => item.startsWith('scm:'))
const personaKey = ref(
  personaLocked
    ? personaByPermissions(basePermissions.value).key
    : mockEnabled.value ? 'manager' : '')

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
  departments: [],
  buyers: [],
  taxRates: [],
  units: [],
  loading: false
})

const navGroups = computed(() => MODULES.map(module => ({
  ...module,
  tabs: module.tabs.filter(tab => permissionSet.value.has(tab.permission))
})).filter(module => permissionSet.value.has(module.permission) && module.tabs.length))

const allowedModules = computed(() => navGroups.value.map(module => module.key))

const initialTabKey = (props.initialTab || readParam('tab') || '').trim()
const activeModule = ref(
  allowedModules.value.includes(initialTabKey) ? initialTabKey : (allowedModules.value[0] || 'supplier'))

const activeSubs = reactive({
  supplier: 'list',
  purchase: 'requisitions',
  inventory: 'warehouses',
  logistics: 'carriers',
  replenishment: 'forecast'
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
  }, 3800)
}

provide('scm', {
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

const tabPermissionNotes = computed(() =>
  effectivePermissions.value.some(item => item.startsWith('scm:'))
    ? []
    : [{ permission: 'scm:supplier:read', label: '查看供应商' }])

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

function refreshAll() {
  moduleKey.value += 1
  loadMeta()
  showToast('已刷新当前页签数据')
}

async function loadMeta() {
  meta.loading = true
  try {
    const data = await client.value.meta()
    meta.departments = data?.departments || []
    meta.buyers = data?.buyers?.length
      ? data.buyers
      : (props.userName ? [{ id: '', name: props.userName }] : [])
    meta.taxRates = data?.taxRates || []
    meta.units = data?.units || []
  } catch {
    meta.departments = []
    meta.buyers = props.userName ? [props.userName] : []
  } finally {
    meta.loading = false
  }
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  if (!mockEnabled.value) {
    personaKey.value = ''
  } else if (!personaKey.value) {
    personaKey.value = 'manager'
  }
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'supplier'
  }
  loadMeta()
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/scm/**，请确认网关与供应链服务已就绪')
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'supplier'
  }
  moduleKey.value += 1
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function retryPermissions() {
  loadMeta()
  moduleKey.value += 1
  showToast('已重新检查权限与数据')
}

watch(() => props.permissions, () => {
  if (mockEnabled.value) {
    return
  }
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'supplier'
  }
})

onMounted(loadMeta)
</script>

<template>
  <div class="scm-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'manager'"
      :view-label="viewLabel"
      :show-persona="mockEnabled && !denied"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
    />

    <div v-if="denied" class="scm-main">
      <div class="scm-card scm-denied">
        <h3>无供应链微应用访问权限</h3>
        <p class="scm-muted">
          当前账号缺少供应链读取权限，无法查看供应商、采购、库存、物流运输与需求补货数据。
          请联系租户管理员在角色中授予
          <code>scm:supplier:read</code>、<code>scm:purchase:read</code>、<code>scm:inventory:read</code>、
          <code>scm:logistics:read</code> 或 <code>scm:replenish:read</code>。
        </p>
        <button class="scm-btn primary" type="button" style="margin-top: 16px;" @click="retryPermissions">
          重新检查权限
        </button>
      </div>
    </div>

    <div v-else class="scm-shell">
      <aside class="scm-side" aria-label="供应链微应用导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div v-for="module in navGroups" :key="module.key" class="scm-nav-group">
          <button
            class="scm-nav-module"
            :class="{ active: activeModule === module.key }"
            type="button"
            @click="setModule(module.key)"
          >
            <span class="scm-nav-icon" aria-hidden="true">{{ module.icon }}</span>
            <span class="scm-nav-module-text">
              <strong>{{ module.label }}</strong>
              <em>{{ module.tabs.length }} 个场景</em>
            </span>
          </button>
          <div v-if="activeModule === module.key" class="scm-nav-sub">
            <button
              v-for="tab in module.tabs"
              :key="tab.key"
              class="scm-nav-item"
              :class="{ active: activeSub === tab.key }"
              type="button"
              @click="setSub(tab.key)"
            >
              {{ tab.label }}
            </button>
          </div>
        </div>
        <div class="scm-side-foot">
          <strong>供应链 · 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          权限 {{ effectivePermissions.length }} 项 · {{ today() }}<br />
          供应商 / 采购 / 库存 / 物流 / 补货五域统一工作台
        </div>
      </aside>

      <main class="scm-main">
        <header class="scm-page-head">
          <div>
            <div class="scm-page-title">
              <span class="scm-kicker">{{ currentModule.kicker }}</span>
              <h1>{{ currentModule.label }}</h1>
              <span class="scm-page-sub">{{ currentTabMeta?.label }}</span>
            </div>
            <p class="scm-page-desc">{{ currentModule.desc }}</p>
          </div>
          <div class="scm-page-actions">
            <span class="scm-muted" style="font-size: 11.5px;">{{ currentModule.label }} · 租户隔离</span>
            <button class="scm-btn small" type="button" @click="refreshAll">刷新</button>
          </div>
        </header>

        <p v-if="tabPermissionNotes.length" class="scm-action-hint">
          当前账号没有任何 scm:* 权限，业务页签不可见；请联系管理员授予供应链权限。
        </p>

        <SupplierModule
          v-if="activeModule === 'supplier'"
          :key="`supplier-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          @sub-change="setSub"
        />

        <PurchaseModule
          v-else-if="activeModule === 'purchase'"
          :key="`purchase-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          @sub-change="setSub"
        />

        <InventoryModule
          v-else-if="activeModule === 'inventory'"
          :key="`inventory-${refreshKey}`"
          :sub="activeSub"
        />

        <LogisticsModule
          v-else-if="activeModule === 'logistics'"
          :key="`logistics-${refreshKey}`"
          :sub="activeSub"
        />

        <ReplenishmentModule
          v-else
          :key="`replenishment-${refreshKey}`"
          :sub="activeSub"
        />

        <footer class="scm-app-foot">
          <span>
            权限口径：<code>scm:supplier:*</code> · <code>scm:purchase:*</code> · <code>scm:inventory:*</code>
            · <code>scm:logistics:*</code> · <code>scm:replenish:*</code>
          </span>
          <span>数据模式：{{ mockEnabled ? '演示数据（可在右上角切换真实接口）' : '真实接口 /api/scm/**' }}</span>
        </footer>
      </main>
    </div>

    <div v-if="toast" class="scm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
