<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onMounted, provide, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import AccountModule from './components/account/AccountModule.vue'
import LeadModule from './components/lead/LeadModule.vue'
import QuoteModule from './components/quote/QuoteModule.vue'
import OrderModule from './components/order/OrderModule.vue'
import MemberModule from './components/member/MemberModule.vue'
import ServiceModule from './components/service/ServiceModule.vue'
import ChannelModule from './components/channel/ChannelModule.vue'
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

const personaLocked = basePermissions.value.some(item => item.startsWith('crm:'))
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
  owners: [],
  industries: [],
  taxRates: [],
  loading: false
})

const navGroups = computed(() => MODULES.map(module => ({
  ...module,
  tabs: module.tabs.filter(tab => permissionSet.value.has(tab.permission))
})).filter(module => module.tabs.length))

const allowedModules = computed(() => navGroups.value.map(module => module.key))

const initialTabKey = (props.initialTab || readParam('tab') || '').trim()
const activeModule = ref(
  allowedModules.value.includes(initialTabKey) ? initialTabKey : (allowedModules.value[0] || 'account'))

const activeSubs = reactive({
  account: 'list',
  lead: 'leads',
  quote: 'quotes',
  order: 'orders',
  member: 'members',
  service: 'requests',
  channel: 'dealers'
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

const focus = reactive({ opportunity: '', quote: '', contract: '' })

const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

provide('crm', {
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
    meta.owners = data?.owners?.length ? data.owners : (props.userName ? [props.userName] : [])
    meta.industries = data?.industries || []
    meta.taxRates = data?.taxRates || []
  } catch {
    meta.owners = props.userName ? [props.userName] : []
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
    personaKey.value = 'director'
  }
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'account'
  }
  loadMeta()
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/crm/**，请确认网关与客户域服务已就绪')
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'account'
  }
  moduleKey.value += 1
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function retryPermissions() {
  loadMeta()
  moduleKey.value += 1
  showToast('已重新检查权限与数据')
}

function openOpportunityFromAccount(item) {
  if (!permissionSet.value.has('crm:opportunity:read')) {
    showToast('缺少商机查看权限 crm:opportunity:read')
    return
  }
  activeModule.value = 'lead'
  activeSubs.lead = 'board'
  focus.opportunity = item.id
}

function openQuoteFromAccount(item) {
  if (!permissionSet.value.has('crm:quote:read')) {
    showToast('缺少报价查看权限 crm:quote:read')
    return
  }
  activeModule.value = 'quote'
  activeSubs.quote = 'quotes'
  focus.quote = item.id
}

function openContractFromAccount(item) {
  if (!permissionSet.value.has('crm:contract:read')) {
    showToast('缺少合同查看权限 crm:contract:read')
    return
  }
  activeModule.value = 'quote'
  activeSubs.quote = 'contracts'
  focus.contract = item.id
}

watch(() => props.permissions, () => {
  if (mockEnabled.value) {
    return
  }
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'account'
  }
})

onMounted(loadMeta)
</script>

<template>
  <div class="crm-app">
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

    <div v-if="denied" class="crm-main">
      <div class="crm-card crm-denied">
        <h3>无客户域微应用访问权限</h3>
        <p class="crm-muted">
          当前账号缺少客户域读取权限，无法查看客户 360、线索与商机、报价与销售合同。
          请联系租户管理员在角色中授予
          <code>crm:account:read</code>、<code>crm:lead:read</code>、
          <code>crm:opportunity:read</code>、<code>crm:quote:read</code>、
          <code>crm:contract:read</code>、<code>crm:order:read</code>、
          <code>crm:member:read</code>、<code>crm:campaign:read</code>、
          <code>crm:service:read</code> 或 <code>crm:channel:read</code>。
        </p>
        <button class="crm-btn primary" type="button" style="margin-top: 16px;" @click="retryPermissions">
          重新检查权限
        </button>
      </div>
    </div>

    <div v-else class="crm-shell">
      <aside class="crm-side" aria-label="客户域微应用导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div v-for="module in navGroups" :key="module.key" class="crm-nav-group">
          <button
            class="crm-nav-module"
            :class="{ active: activeModule === module.key }"
            type="button"
            @click="setModule(module.key)"
          >
            <span class="crm-nav-icon" aria-hidden="true">{{ module.icon }}</span>
            <span class="crm-nav-module-text">
              <strong>{{ module.label }}</strong>
              <em>{{ module.tabs.length }} 个场景</em>
            </span>
          </button>
          <div v-if="activeModule === module.key" class="crm-nav-sub">
            <button
              v-for="tab in module.tabs"
              :key="tab.key"
              class="crm-nav-item"
              :class="{ active: activeSub === tab.key }"
              type="button"
              @click="setSub(tab.key)"
            >
              {{ tab.label }}
            </button>
          </div>
        </div>
        <div class="crm-side-foot">
          <strong>客户域 · 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          权限 {{ effectivePermissions.length }} 项 · {{ today() }}<br />
          客户 / 线索 / 商机 / 报价 / 合同 / 订单 / 会员营销 / 售后工单 / 渠道经销 统一工作台
        </div>
      </aside>

      <main class="crm-main">
        <header class="crm-page-head">
          <div>
            <div class="crm-page-title">
              <span class="crm-kicker">{{ currentModule.kicker }}</span>
              <h1>{{ currentModule.label }}</h1>
              <span class="crm-page-sub">{{ currentTabMeta?.label }}</span>
            </div>
            <p class="crm-page-desc">{{ currentModule.desc }}</p>
          </div>
          <div class="crm-page-actions">
            <span class="crm-muted" style="font-size: 11.5px;">{{ currentModule.label }} · 租户隔离</span>
            <button class="crm-btn small" type="button" @click="refreshAll">刷新</button>
          </div>
        </header>

        <AccountModule
          v-if="activeModule === 'account'"
          :key="`account-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
          @sub-change="setSub"
          @open-opportunity="openOpportunityFromAccount"
          @open-quote="openQuoteFromAccount"
          @open-contract="openContractFromAccount"
        />

        <LeadModule
          v-else-if="activeModule === 'lead'"
          :key="`lead-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
          :focus-id="focus.opportunity"
          @sub-change="setSub"
          @focus-consumed="focus.opportunity = ''"
        />

        <QuoteModule
          v-else-if="activeModule === 'quote'"
          :key="`quote-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
          :focus-quote-id="focus.quote"
          :focus-contract-id="focus.contract"
          @focus-consumed="focus.quote = ''; focus.contract = ''"
        />

        <OrderModule
          v-else-if="activeModule === 'order'"
          :key="`order-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
        />

        <MemberModule
          v-else-if="activeModule === 'member'"
          :key="`member-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
        />

        <ServiceModule
          v-else-if="activeModule === 'service'"
          :key="`service-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
        />

        <ChannelModule
          v-else
          :key="`channel-${refreshKey}`"
          :sub="activeSub"
          :meta="meta"
          :permission-set="permissionSet"
        />

        <footer class="crm-app-foot">
          <span>权限口径：<code>crm:account:*</code> · <code>crm:lead:*</code> · <code>crm:opportunity:*</code> · <code>crm:quote:*</code> · <code>crm:contract:*</code> · <code>crm:order:*</code> · <code>crm:member:*</code> · <code>crm:campaign:*</code> · <code>crm:service:*</code> · <code>crm:channel:*</code></span>
          <span>数据模式：{{ mockEnabled ? '演示数据（可在右上角切换真实接口）' : '真实接口 /api/crm/**' }}</span>
        </footer>
      </main>
    </div>

    <div v-if="toast" class="crm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
