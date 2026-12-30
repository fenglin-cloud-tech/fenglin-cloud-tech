<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onMounted, provide, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import DashboardModule from './components/dashboard/DashboardModule.vue'
import AnalysisModule from './components/analysis/AnalysisModule.vue'
import MetricModule from './components/metric/MetricModule.vue'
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
  initialDashboard: { type: String, default: '' },
  initialMetric: { type: String, default: '' }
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
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled())

const personaLocked = basePermissions.value.some(item => String(item).startsWith('bi:'))
const personaKey = ref(
  personaLocked
    ? personaByPermissions(basePermissions.value).key
    : mockEnabled.value ? 'analyst' : '')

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

const navModules = computed(() => MODULES
  .map(module => ({
    ...module,
    tabs: module.tabs.filter(tab => permissionSet.value.has(tab.permission))
  }))
  .filter(module => module.tabs.length))

const allowedModules = computed(() => navModules.value.map(module => module.key))

const requestedTab = (props.initialTab || readParam('tab') || '').trim()
const activeModule = ref(
  allowedModules.value.includes(requestedTab) ? requestedTab : (allowedModules.value[0] || 'dashboard'))

const activeSubs = reactive({ dashboard: 'list', analysis: 'query', metric: 'metrics' })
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
    const allowed = module?.tabs
      .filter(tab => permissionSet.value.has(tab.permission))
      .map(tab => tab.key) || []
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

const refreshToken = ref(0)
const bootDashboard = ref((props.initialDashboard || readParam('dashboard') || '').trim())
const bootMetric = ref((props.initialMetric || readParam('metric') || '').trim())
const bootDataset = ref((readParam('dataset') || '').trim())
const autoRun = ref(['1', 'true'].includes(readParam('autoquery')))

const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

provide('bi', {
  client,
  permissionSet,
  showToast,
  userName: props.userName || '当前用户'
})

const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  return mockEnabled.value && personaKey.value ? `${findPersona(personaKey.value).label}视角` : ''
})

function ensureActiveModule() {
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'dashboard'
  }
}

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
  activeSubs[activeModule.value] = key
}

function refreshAll() {
  refreshToken.value += 1
  showToast(activeModule.value === 'analysis' ? '已刷新分析数据' : '已刷新当前页签数据')
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  if (!mockEnabled.value) {
    personaKey.value = ''
  } else if (!personaKey.value) {
    personaKey.value = 'analyst'
  }
  ensureActiveModule()
  refreshToken.value += 1
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/bi/**，请确认网关与数据域服务已就绪'
  )
}

function changePersona(key) {
  personaKey.value = key
  ensureActiveModule()
  refreshToken.value += 1
  showToast(`已切换到「${findPersona(key).label}」视角（演示）`)
}

function retryPermissions() {
  refreshToken.value += 1
  showToast('已重新检查权限与数据')
}

watch(() => props.permissions, () => {
  if (mockEnabled.value) {
    return
  }
  ensureActiveModule()
})

watch(activeModule, value => {
  if (value !== 'dashboard') {
    bootDashboard.value = ''
  }
  if (value !== 'metric') {
    bootMetric.value = ''
  }
})

onMounted(() => {
  ensureActiveModule()
})
</script>

<template>
  <div class="bi-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'analyst'"
      :view-label="viewLabel"
      :show-persona="mockEnabled && !denied"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
    />

    <div v-if="denied" class="bi-main bi-denied-wrap">
      <div class="bi-panel bi-denied">
        <span class="bi-denied-mark" aria-hidden="true">403</span>
        <h2>当前账号没有数据域访问权限</h2>
        <p class="bi-muted">
          数据域微应用按 <code>bi:dashboard:*</code>、<code>bi:report:*</code>、
          <code>bi:metric:*</code> 与 <code>bi:asset:read</code> 控制入口。
          当前账号未获得任何数据权限，驾驶舱、自助分析与指标资产页签均不可见。
          请联系租户管理员在角色中授予相应权限，或切换演示视角查看功能。
        </p>
        <div class="bi-denied-actions">
          <button class="bi-btn primary" type="button" @click="retryPermissions">重新检查权限</button>
          <button v-if="mockEnabled" class="bi-btn ghost" type="button" @click="changePersona('viewer')">
            切换为只读访客
          </button>
        </div>
      </div>
    </div>

    <div v-else class="bi-shell">
      <aside class="bi-side" aria-label="数据域导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div class="bi-side-head">
          <span class="bi-side-kicker">DATA OPERATING SYSTEM</span>
          <strong>数据域工作台</strong>
        </div>

        <nav>
          <div v-for="module in navModules" :key="module.key" class="bi-nav-group">
            <button
              class="bi-nav-module"
              :class="{ active: activeModule === module.key }"
              type="button"
              @click="setModule(module.key)"
            >
              <span class="bi-nav-index bi-num">{{ module.icon }}</span>
              <span class="bi-nav-text">
                <strong>{{ module.label }}</strong>
                <em>{{ module.kicker }}</em>
              </span>
            </button>
            <div v-if="activeModule === module.key" class="bi-nav-sub">
              <button
                v-for="tab in module.tabs"
                :key="tab.key"
                class="bi-nav-item"
                :class="{ active: activeSub === tab.key }"
                type="button"
                @click="setSub(tab.key)"
              >
                {{ tab.label }}
              </button>
            </div>
          </div>
        </nav>

        <div class="bi-side-foot">
          <span class="bi-side-foot-label">当前租户</span>
          <strong>{{ tenantName || '丰麟云创示范集团' }}</strong>
          <span class="bi-muted">{{ today() }} · 权限 {{ effectivePermissions.length }} 项</span>
          <span class="bi-side-foot-note">
            {{ mockEnabled ? '演示数据运行中' : '真实接口 /api/bi/**' }}
          </span>
        </div>
      </aside>

      <main class="bi-main">
        <header class="bi-page-head">
          <div class="bi-page-title">
            <span class="bi-kicker">{{ currentModule.kicker }}</span>
            <h1>{{ currentModule.label }}</h1>
            <span class="bi-page-sub">{{ currentTabMeta?.label }}</span>
          </div>
          <p class="bi-page-desc">{{ currentModule.description }}</p>
          <div class="bi-page-actions">
            <span class="bi-muted">{{ viewMode === 'full' ? '完整权限' : viewMode === 'operator' ? '操作权限' : '只读权限' }}</span>
            <button class="bi-btn small" type="button" @click="refreshAll">刷新</button>
          </div>
        </header>

        <DashboardModule
          v-if="activeModule === 'dashboard'"
          :sub="activeSub"
          :refresh-token="refreshToken"
          :initial-dashboard="bootDashboard"
        />

        <AnalysisModule
          v-else-if="activeModule === 'analysis'"
          :sub="activeSub"
          :refresh-token="refreshToken"
          :auto-run="autoRun"
          :initial-dataset="bootDataset"
          @sub-change="setSub"
        />

        <MetricModule
          v-else
          :sub="activeSub"
          :refresh-token="refreshToken"
          :initial-metric="bootMetric"
        />
      </main>
    </div>

    <div v-if="toast" class="bi-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
