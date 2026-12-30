<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onMounted, provide, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import PosModule from './components/pos/PosModule.vue'
import PromoModule from './components/promo/PromoModule.vue'
import OmniModule from './components/omni/OmniModule.vue'
import StockModule from './components/stock/StockModule.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import { MODULES, MODULE_MAP, PERSONAS, normalizeTabKey } from './constants'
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

const WORKSPACE_KEY = 'fl.pos.workspace'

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

function readWorkspace() {
  if (typeof window === 'undefined') {
    return {}
  }
  try {
    return JSON.parse(window.localStorage.getItem(WORKSPACE_KEY) || '{}')
  } catch {
    return {}
  }
}

const basePermissions = computed(() =>
  (Array.isArray(props.permissions) ? props.permissions : []).filter(Boolean))

// 令牌过期/版本失效后置位：本地立即收起收银台、促销与库存操作入口
const sessionExpired = ref(false)

const mockEnabled = ref(
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled(Boolean(props.token)))

const personaLocked = basePermissions.value.some(item => item.startsWith('crm:'))
const personaKey = ref(
  personaLocked
    ? personaByPermissions(basePermissions.value).key
    : mockEnabled.value ? 'manager' : '')

const initialPersona = readParam('persona')
if (mockEnabled.value && PERSONAS.some(item => item.key === initialPersona)) {
  personaKey.value = initialPersona
}

const effectivePermissions = computed(() => {
  if (sessionExpired.value) {
    return []
  }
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
  userName: props.userName,
  onAuthError: () => {
    sessionExpired.value = true
  }
}))

const navGroups = computed(() => MODULES.map(module => ({
  ...module,
  tabs: module.tabs.filter(tab => permissionSet.value.has(tab.permission))
})).filter(module => module.tabs.length))

const allowedModules = computed(() => navGroups.value.map(module => module.key))

const initialTabKey = normalizeTabKey(props.initialTab || readParam('tab') || '')
const activeModule = ref(
  allowedModules.value.includes(initialTabKey) ? initialTabKey : (allowedModules.value[0] || 'cashier'))

const activeSubs = reactive({
  cashier: 'workstation',
  promo: 'promotions',
  omni: 'orders',
  stock: 'stocks'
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

const refreshKey = ref(0)

const stores = reactive({ items: [], loading: false, error: '' })
const workspace = reactive({ storeId: '', registerId: '' })

const activeStore = computed(() =>
  stores.items.find(item => item.id === workspace.storeId) || null)

function persistWorkspace() {
  try {
    window.localStorage.setItem(WORKSPACE_KEY, JSON.stringify({
      storeId: workspace.storeId,
      registerId: workspace.registerId
    }))
  } catch {
    // 隐私模式下忽略
  }
}

async function loadStores({ silent = false } = {}) {
  stores.loading = true
  stores.error = ''
  try {
    const items = await client.value.stores({})
    stores.items = Array.isArray(items) ? items : []
    const saved = readWorkspace()
    const candidates = stores.items.filter(item => item.status === 'ACTIVE')
    const preferred = stores.items.find(item => item.id === workspace.storeId)
      || stores.items.find(item => item.id === saved.storeId)
      || candidates[0]
      || stores.items[0]
    if (preferred && preferred.id !== workspace.storeId) {
      workspace.storeId = preferred.id
      workspace.registerId = ''
    } else if (!preferred) {
      workspace.storeId = ''
      workspace.registerId = ''
    }
    persistWorkspace()
    if (!silent && !stores.items.length) {
      showToast('未获取到门店，请确认 /api/crm/retail/stores 已就绪')
    }
  } catch (error) {
    stores.items = []
    stores.error = error.message
    if (!silent) {
      showToast(`门店加载失败：${error.message}`)
    }
  } finally {
    stores.loading = false
  }
}

function setStore(storeId) {
  if (storeId === workspace.storeId) {
    return
  }
  workspace.storeId = storeId
  workspace.registerId = ''
  persistWorkspace()
  refreshKey.value += 1
  const store = activeStore.value
  if (store) {
    showToast(`已切换到 ${store.name}`)
  }
}

function setRegister(registerId) {
  workspace.registerId = registerId
  persistWorkspace()
}

const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

provide('pos', {
  client,
  permissionSet,
  showToast,
  userName: props.userName || '当前用户',
  workspace,
  stores,
  loadStores,
  setStore,
  setRegister
})

const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  return mockEnabled.value && personaKey.value ? `${findPersona(personaKey.value).label}视图` : ''
})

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
  refreshKey.value += 1
  loadStores({ silent: true })
  showToast('已刷新当前页签数据')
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
    activeModule.value = allowedModules.value[0] || 'cashier'
  }
  workspace.registerId = ''
  loadStores({ silent: true })
  showToast(
    mockEnabled.value
      ? '已切换到演示数据，可直接体验扫码开单与全渠道履约'
      : '已切换到真实接口 /api/crm/**，请确认网关与客户域零售服务已就绪')
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'cashier'
  }
  refreshKey.value += 1
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function retryPermissions() {
  loadStores({ silent: true })
  refreshKey.value += 1
  showToast('已重新检查权限与门店数据')
}

watch(() => props.permissions, () => {
  if (mockEnabled.value) {
    return
  }
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'cashier'
  }
})

watch(mockEnabled, () => {
  loadStores({ silent: true })
})

onMounted(() => loadStores())
</script>

<template>
  <div class="pos-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'manager'"
      :view-label="viewLabel"
      :show-persona="mockEnabled && !denied"
      :stores="stores.items"
      :store-id="workspace.storeId"
      :loading-stores="stores.loading"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
      @store-change="setStore"
      @reload-stores="loadStores()"
    />

    <div v-if="sessionExpired" class="pos-main">
      <div class="pos-card pos-denied">
        <h3>登录态已失效</h3>
        <p class="pos-muted">
          令牌已过期或账号角色变更导致令牌版本失效，本地会话已清理，收银台与其他操作入口已收起。
          请返回工作台重新登录后再继续。
        </p>
      </div>
    </div>

    <div v-else-if="denied" class="pos-main">
      <div class="pos-card pos-denied">
        <h3>无零售 POS 访问权限</h3>
        <p class="pos-muted">
          当前账号缺少零售域读取权限，无法查看门店收银、促销、全渠道与库存对账。
          请联系租户管理员授予
          <code>crm:retail:read</code>、<code>crm:pos:read</code>、
          <code>crm:promo:read</code>、<code>crm:omni:read</code> 或
          <code>crm:inventory:read</code>。
        </p>
        <button class="pos-btn primary" type="button" style="margin-top: 16px;" @click="retryPermissions">
          重新检查权限
        </button>
      </div>
    </div>

    <div v-else class="pos-shell">
      <aside class="pos-side" aria-label="零售 POS 导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div v-for="module in navGroups" :key="module.key" class="pos-nav-group">
          <button
            class="pos-nav-module"
            :class="{ active: activeModule === module.key }"
            type="button"
            @click="setModule(module.key)"
          >
            <span class="pos-nav-icon" aria-hidden="true">{{ module.icon }}</span>
            <span class="pos-nav-module-text">
              <strong>{{ module.label }}</strong>
              <em>{{ module.tabs.length }} 个场景</em>
            </span>
          </button>
          <div v-if="activeModule === module.key" class="pos-nav-sub">
            <button
              v-for="tab in module.tabs"
              :key="tab.key"
              class="pos-nav-item"
              :class="{ active: activeSub === tab.key }"
              type="button"
              @click="setSub(tab.key)"
            >
              {{ tab.label }}
            </button>
          </div>
        </div>
        <div class="pos-side-foot">
          <strong>零售域 · POS 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          门店 {{ activeStore?.name || '未选择' }}<br />
          权限 {{ effectivePermissions.length }} 项 · {{ today() }}<br />
          收银 / 班次 / 促销 / 全渠道 / 库存 统一工作台
        </div>
      </aside>

      <main class="pos-main">
        <header class="pos-page-head">
          <div>
            <div class="pos-page-title">
              <span class="pos-kicker">{{ currentModule.kicker }}</span>
              <h1>{{ currentModule.label }}</h1>
              <span class="pos-page-sub">{{ currentTabMeta?.label }}</span>
            </div>
            <p class="pos-page-desc">{{ currentModule.desc }}</p>
          </div>
          <div class="pos-page-actions">
            <span class="pos-muted" style="font-size: 11.5px;">
              {{ activeStore ? `${activeStore.storeNo} · ${activeStore.region || '未分区域'}` : '未选择门店' }}
            </span>
            <button class="pos-btn small" type="button" @click="refreshAll">刷新</button>
          </div>
        </header>

        <PosModule
          v-if="activeModule === 'cashier'"
          :key="`cashier-${refreshKey}-${mockEnabled}`"
          :sub="activeSub"
          :store-id="workspace.storeId"
          :store="activeStore"
          @sub-change="setSub"
        />

        <PromoModule
          v-else-if="activeModule === 'promo'"
          :key="`promo-${refreshKey}-${mockEnabled}`"
          :sub="activeSub"
          :store-id="workspace.storeId"
        />

        <OmniModule
          v-else-if="activeModule === 'omni'"
          :key="`omni-${refreshKey}-${mockEnabled}`"
          :sub="activeSub"
          :store-id="workspace.storeId"
        />

        <StockModule
          v-else
          :key="`stock-${refreshKey}-${mockEnabled}`"
          :sub="activeSub"
          :store-id="workspace.storeId"
        />

        <footer class="pos-app-foot">
          <span>
            权限口径：<code>crm:retail:*</code> · <code>crm:pos:*</code> ·
            <code>crm:promo:*</code> · <code>crm:omni:*</code> · <code>crm:inventory:*</code>
          </span>
          <span>数据模式：{{ mockEnabled ? '演示数据（可在右上角切换真实接口）' : '真实接口 /api/crm/**' }}</span>
        </footer>
      </main>
    </div>

    <div v-if="toast" class="pos-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
