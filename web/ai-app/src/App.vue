<script setup>
import { computed, onMounted, provide, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import ForecastModule from './components/forecast/ForecastModule.vue'
import RiskModule from './components/risk/RiskModule.vue'
import AuditModule from './components/audit/AuditModule.vue'
import AssistantModule from './components/assistant/AssistantModule.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import { MODULES, MODULE_MAP, PERSONAS, permissionLabel } from './constants'
import {
  createPermissionSet,
  findPersona,
  personaByPermissions,
  resolveViewMode,
  visibleModules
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
  mock: { type: null, default: null },
  // 仅独立演示入口开启：允许切换演示视角；工作台装载时严格使用透传权限
  demo: { type: Boolean, default: false },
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
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled())

const personaKey = ref(
  props.demo ? 'analyst' : personaByPermissions(basePermissions.value).key)

const initialPersona = readParam('persona')
if (props.demo && PERSONAS.some(item => item.key === initialPersona)) {
  personaKey.value = initialPersona
}

const effectivePermissions = computed(() => {
  // 独立演示入口可通过视角切换权限；工作台透传的 ai:* 权限优先
  if (props.demo && mockEnabled.value && personaKey.value) {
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

const navModules = computed(() => visibleModules(permissionSet.value))

const allowedModules = computed(() => navModules.value.map(module => module.key))

const noVisibleTabs = computed(() => !denied.value && navModules.value.length === 0)

const requestedTab = (props.initialTab || readParam('tab') || '').trim()
const activeModule = ref(
  allowedModules.value.includes(requestedTab) ? requestedTab : (allowedModules.value[0] || 'forecast'))

const requestedSub = (props.initialSub || readParam('sub') || '').trim()
const bootSub = reactive({ risk: requestedSub === 'anomaly' ? 'anomaly' : 'churn' })

const currentModule = computed(() => MODULE_MAP[activeModule.value] || MODULES[0])

const refreshToken = ref(0)
const bootTicket = ref((readParam('ticket') || '').trim())
const bootSession = ref((readParam('session') || '').trim())
const bootMetric = ref((readParam('metric') || '').trim())
const bootDimension = ref((readParam('dimension') || '').trim())
const bootModel = ref((readParam('model') || '').trim())

const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

provide('ai', {
  client,
  permissionSet,
  showToast,
  userName: props.userName || '当前用户'
})

const modeNote = computed(() =>
  mockEnabled.value ? '演示数据 · 模型与单据均为只读样例' : '真实接口 /api/ai/**')

const permissionNotes = computed(() => MODULES
  .filter(module => !permissionSet.value.has(module.permission))
  .map(module => ({
    key: module.key,
    label: module.label,
    permission: module.permission,
    permissionLabel: permissionLabel(module.permission)
  })))

function ensureActiveModule() {
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'forecast'
  }
}

function setModule(key) {
  if (!allowedModules.value.includes(key)) {
    return
  }
  activeModule.value = key
}

function refreshAll() {
  refreshToken.value += 1
  showToast(`已刷新「${currentModule.value.label}」数据`)
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  if (!mockEnabled.value) {
    personaKey.value = ''
  } else if (props.demo && !personaKey.value) {
    personaKey.value = 'analyst'
  }
  ensureActiveModule()
  refreshToken.value += 1
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/ai/**，请确认网关与智能域服务已就绪'
  )
}

function changePersona(key) {
  if (!props.demo) {
    return
  }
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
  if (value !== 'audit') {
    bootTicket.value = ''
  }
  if (value !== 'assistant') {
    bootSession.value = ''
  }
})

onMounted(() => {
  ensureActiveModule()
})
</script>

<template>
  <div class="ai-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'analyst'"
      :show-persona="demo && mockEnabled && !denied"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
    />

    <div v-if="denied" class="ai-main ai-denied-wrap">
      <div class="ai-panel ai-denied">
        <span class="ai-denied-mark" aria-hidden="true">403</span>
        <h2>当前账号没有智能域访问权限</h2>
        <p class="ai-muted">
          智能域微应用按 <code>ai:forecast:read</code>、<code>ai:risk:read</code>、
          <code>ai:audit:read</code> 与 <code>ai:assistant:ask</code> 控制页签入口。
          当前账号未获得任何智能域权限，经营预测、风险预警、智能审单与智能问答均不可见。
          请联系租户管理员在角色中授予相应权限，或切换演示视角查看功能。
        </p>
        <div class="ai-denied-actions">
          <button class="ai-btn primary" type="button" @click="retryPermissions">重新检查权限</button>
          <button v-if="demo && mockEnabled" class="ai-btn ghost" type="button" @click="changePersona('viewer')">
            切换为只读访客
          </button>
        </div>
      </div>
    </div>

    <div v-else-if="noVisibleTabs" class="ai-main ai-denied-wrap">
      <div class="ai-panel ai-denied">
        <span class="ai-denied-mark" aria-hidden="true">403</span>
        <h2>当前账号没有可访问的智能域页签</h2>
        <p class="ai-muted">
          已获得部分智能域权限，但缺少页签读取权限。页签按
          <code>ai:forecast:read</code>、<code>ai:risk:read</code>、<code>ai:audit:read</code>
          与 <code>ai:assistant:ask</code> 控制，请补充相应读权限后重试。
        </p>
        <div class="ai-denied-actions">
          <button class="ai-btn primary" type="button" @click="retryPermissions">重新检查权限</button>
        </div>
      </div>
    </div>

    <div v-else class="ai-shell">
      <div class="ai-shell-head">
        <nav class="ai-tabs" aria-label="智能域页签">
          <button
            v-for="module in navModules"
            :key="module.key"
            class="ai-tab"
            :class="{ active: activeModule === module.key }"
            type="button"
            @click="setModule(module.key)"
          >
            <span class="ai-tab-index ai-num">{{ module.icon }}</span>
            <span class="ai-tab-text">
              <strong>{{ module.label }}</strong>
              <em>{{ module.kicker }}</em>
            </span>
          </button>
        </nav>

        <div class="ai-shell-status">
          <span class="ai-status-dot" :class="{ 'is-real': !mockEnabled }" aria-hidden="true"></span>
          <span class="ai-status-text">{{ modeNote }}</span>
          <span class="ai-muted ai-status-sep">·</span>
          <span class="ai-muted">{{ today() }}</span>
        </div>
      </div>

      <main class="ai-main">
        <header class="ai-page-head">
          <div class="ai-page-title">
            <span class="ai-kicker">{{ currentModule.kicker }}</span>
            <h1>{{ currentModule.label }}</h1>
            <span class="ai-page-sub">{{ currentModule.description }}</span>
          </div>
          <div class="ai-page-actions">
            <span class="ai-muted">{{ viewMode === 'full' ? '完整权限' : viewMode === 'operator' ? '操作权限' : '只读权限' }}</span>
            <button class="ai-btn small" type="button" @click="refreshAll">刷新</button>
          </div>
        </header>

        <div v-if="permissionNotes.length" class="ai-permission-note" role="note">
          <span class="ai-permission-icon" aria-hidden="true">锁</span>
          <div>
            <strong>当前角色权限受限</strong>
            <p>
              以下页签已按权限隐藏：
              <span v-for="note in permissionNotes" :key="note.key" class="ai-permission-item">
                {{ note.label }}<code>{{ note.permission }}</code>
              </span>
            </p>
          </div>
        </div>

        <ForecastModule
          v-if="activeModule === 'forecast'"
          :refresh-token="refreshToken"
          :initial-metric="bootMetric"
          :initial-dimension="bootDimension"
          :initial-model="bootModel"
        />

        <RiskModule
          v-else-if="activeModule === 'risk'"
          :sub="bootSub.risk"
          :refresh-token="refreshToken"
        />

        <AuditModule
          v-else-if="activeModule === 'audit'"
          :refresh-token="refreshToken"
          :initial-ticket="bootTicket"
        />

        <AssistantModule
          v-else
          :refresh-token="refreshToken"
          :initial-session="bootSession"
        />
      </main>
    </div>

    <div v-if="toast" class="ai-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
