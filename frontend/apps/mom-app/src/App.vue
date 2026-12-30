<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, provide, reactive, ref } from 'vue'
import AppHeader from './components/AppHeader.vue'
import BomListView from './components/bom/BomListView.vue'
import BomTreeView from './components/bom/BomTreeView.vue'
import BomDetailDrawer from './components/bom/BomDetailDrawer.vue'
import RoutingView from './components/bom/RoutingView.vue'
import EcnView from './components/bom/EcnView.vue'
import MpsView from './components/planning/MpsView.vue'
import MrpView from './components/planning/MrpView.vue'
import CapacityView from './components/planning/CapacityView.vue'
import ApsGanttView from './components/planning/ApsGanttView.vue'
import WorkOrderView from './components/planning/WorkOrderView.vue'
import DispatchView from './components/execution/DispatchView.vue'
import ReportView from './components/execution/ReportView.vue'
import BarcodeView from './components/execution/BarcodeView.vue'
import WipView from './components/execution/WipView.vue'
import AndonView from './components/execution/AndonView.vue'
import BoardView from './components/execution/BoardView.vue'
import InspectionView from './components/quality/InspectionView.vue'
import SamplingView from './components/quality/SamplingView.vue'
import NcrView from './components/quality/NcrView.vue'
import TraceView from './components/quality/TraceView.vue'
import SpcView from './components/quality/SpcView.vue'
import AssetView from './components/equipment/AssetView.vue'
import MaintenanceView from './components/equipment/MaintenanceView.vue'
import RepairView from './components/equipment/RepairView.vue'
import SpareView from './components/equipment/SpareView.vue'
import OeeView from './components/equipment/OeeView.vue'
import CostStandardsView from './components/cost/CostStandardsView.vue'
import CostRollupView from './components/cost/CostRollupView.vue'
import CostCollectView from './components/cost/CostCollectView.vue'
import CostSettleView from './components/cost/CostSettleView.vue'
import CostVarianceView from './components/cost/CostVarianceView.vue'
import CostRestorationView from './components/cost/CostRestorationView.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import { MODULES, MODULE_MAP, MOM_PERMISSIONS, PERSONAS } from './constants'
import { createPermissionSet, personaByPermissions, resolveViewMode } from './permissions'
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
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled())

const personaLocked = basePermissions.value.some(item => String(item).startsWith('mom:'))
const personaKey = ref(
  mockEnabled.value
    ? (PERSONAS.some(item => item.key === readParam('persona')) ? readParam('persona') : 'manager')
    : (personaLocked ? personaByPermissions(basePermissions.value) : 'manager'))

const effectivePermissions = computed(() => {
  if (mockEnabled.value && personaKey.value) {
    return PERSONAS.find(item => item.key === personaKey.value)?.permissions || []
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

const navGroups = computed(() => MODULES.map(module => ({
  ...module,
  tabs: module.tabs.filter(tab => permissionSet.value.has(tab.permission))
})).filter(module => module.tabs.length))

const allowedModules = computed(() => navGroups.value.map(module => module.key))

const requestedModule = (props.initialTab || readParam('tab') || '').trim()
const activeModule = ref(
  allowedModules.value.includes(requestedModule) ? requestedModule : (allowedModules.value[0] || 'bom'))

const activeSubs = reactive({
  bom: 'boms',
  planning: 'mps',
  execution: 'dispatch',
  quality: 'inspection',
  equipment: 'assets',
  cost: 'standards'
})
const requestedSub = (props.initialSub || readParam('sub') || '').trim()
if (requestedSub) {
  const module = MODULE_MAP[activeModule.value]
  if (module?.tabs.some(tab => tab.key === requestedSub && permissionSet.value.has(tab.permission))) {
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

const detailBomId = ref('')
const initialDetail = (readParam('bom') || '').trim()
if (initialDetail && activeModule.value === 'bom' && ['boms', ''].includes(activeSub.value)) {
  detailBomId.value = initialDetail
}
const selectedBomId = ref(initialDetail)
const ecnSeedBom = ref('')
const ecnSeedKey = ref(0)

const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

provide('mom', {
  client,
  permissionSet,
  showToast,
  userName: props.userName || '当前用户'
})

const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  if (!mockEnabled.value) {
    return viewMode.value === 'full' ? '全权限' : viewMode.value === 'readonly' ? '只读视图' : '受限视图'
  }
  return `${PERSONAS.find(item => item.key === personaKey.value)?.label || '制造运营经理'}视图`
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

function openDetail(bomId) {
  detailBomId.value = bomId
}

function goRouting(bomId) {
  detailBomId.value = ''
  selectedBomId.value = bomId
  setModule('bom')
  setSub('routing')
}

function createEcnFromBom(bom) {
  detailBomId.value = ''
  setModule('bom')
  setSub('ecn')
  ecnSeedBom.value = bom.id
  ecnSeedKey.value += 1
}

function refreshAll() {
  moduleKey.value += 1
  showToast('已刷新当前页签数据')
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  personaKey.value = mockEnabled.value ? 'manager' : personaByPermissions(basePermissions.value)
  detailBomId.value = ''
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'bom'
  }
  moduleKey.value += 1
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/mom/**，请确认网关与制造域服务已就绪')
}

function changePersona(key) {
  if (!PERSONAS.some(item => item.key === key)) {
    return
  }
  personaKey.value = key
  detailBomId.value = ''
  if (!allowedModules.value.includes(activeModule.value)) {
    activeModule.value = allowedModules.value[0] || 'bom'
  }
  moduleKey.value += 1
  const persona = PERSONAS.find(item => item.key === key)
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function retryPermissions() {
  moduleKey.value += 1
  showToast(mockEnabled.value ? '已重新检查演示视角权限' : '已重新检查权限')
}
</script>

<template>
  <div class="mom-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey"
      :view-label="viewLabel"
      :show-persona="mockEnabled"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
    />

    <div v-if="denied" class="mom-main">
      <div class="mom-card mom-denied">
        <h3>无制造域微应用访问权限</h3>
        <p class="mom-muted">
          当前账号缺少制造域读取权限，无法查看工艺与 BOM、生产计划与排程、车间执行、质量管理、
          设备与 TPM、成本核算。请联系租户管理员在角色中授予
          <code>mom:bom:read</code>、<code>mom:plan:read</code>、<code>mom:execution:read</code>、
          <code>mom:quality:read</code>、<code>mom:equipment:read</code> 或 <code>mom:cost:read</code>；
          维护动作还需要对应的 <code>mom:*:write</code> 权限。
        </p>
        <p v-if="mockEnabled" class="mom-muted">
          当前为演示模式，可在右上角切换到「制造运营经理」等视角查看完整功能。
        </p>
        <button class="mom-btn primary" type="button" style="margin-top: 16px;" @click="retryPermissions">
          重新检查权限
        </button>
      </div>
    </div>

    <div v-else class="mom-shell">
      <aside class="mom-side" aria-label="制造域微应用导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div v-for="module in navGroups" :key="module.key" class="mom-nav-group">
          <button
            class="mom-nav-module"
            :class="{ active: activeModule === module.key }"
            type="button"
            @click="setModule(module.key)"
          >
            <span class="mom-nav-icon" aria-hidden="true">{{ module.icon }}</span>
            <span class="mom-nav-module-text">
              <strong>{{ module.label }}</strong>
              <em>{{ module.tabs.length }} 个场景</em>
            </span>
          </button>
          <div v-if="activeModule === module.key" class="mom-nav-sub">
            <button
              v-for="tab in module.tabs"
              :key="tab.key"
              class="mom-nav-item"
              :class="{ active: activeSub === tab.key }"
              type="button"
              @click="setSub(tab.key)"
            >
              {{ tab.label }}
            </button>
          </div>
        </div>
        <div class="mom-side-foot">
          <strong>制造域 · 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          权限 {{ effectivePermissions.length }} 项 · {{ today() }}<br />
          BOM / 计划 / 执行 / 质量 / 设备 / 成本统一工作台
        </div>
      </aside>

      <main class="mom-main">
        <header class="mom-page-head">
          <div>
            <div class="mom-page-title">
              <span class="mom-kicker">{{ currentModule.kicker }}</span>
              <h1>{{ currentModule.label }}</h1>
              <span class="mom-page-sub">{{ currentTabMeta?.label }}</span>
            </div>
            <p class="mom-page-desc">{{ currentModule.desc }}</p>
          </div>
          <div class="mom-page-actions">
            <span class="mom-muted" style="font-size: 11.5px;">{{ currentModule.label }} · 租户隔离</span>
            <button class="mom-btn small" type="button" @click="refreshAll">刷新</button>
          </div>
        </header>

        <template v-if="activeModule === 'bom'">
          <BomListView
            v-if="activeSub === 'boms'"
            :key="`boms-${refreshKey}`"
            :permission-set="permissionSet"
            @open="openDetail"
            @create-ecn="createEcnFromBom"
          />
          <BomTreeView
            v-else-if="activeSub === 'tree'"
            :key="`tree-${refreshKey}`"
            :permission-set="permissionSet"
            :initial-bom-id="selectedBomId"
          />
          <RoutingView
            v-else-if="activeSub === 'routing'"
            :key="`routing-${refreshKey}-${selectedBomId}`"
            :permission-set="permissionSet"
            :initial-bom-id="selectedBomId"
          />
          <EcnView
            v-else
            :key="`ecn-${refreshKey}-${ecnSeedKey}`"
            :permission-set="permissionSet"
            :seed-bom-id="ecnSeedBom"
            @seed-consumed="ecnSeedBom = ''"
          />
        </template>

        <template v-else-if="activeModule === 'planning'">
          <MpsView
            v-if="activeSub === 'mps'"
            :key="`mps-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <MrpView
            v-else-if="activeSub === 'mrp'"
            :key="`mrp-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <CapacityView
            v-else-if="activeSub === 'capacity'"
            :key="`capacity-${refreshKey}`"
          />
          <ApsGanttView
            v-else-if="activeSub === 'aps'"
            :key="`aps-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <WorkOrderView
            v-else
            :key="`orders-${refreshKey}`"
            :permission-set="permissionSet"
          />
        </template>

        <template v-else-if="activeModule === 'execution'">
          <DispatchView
            v-if="activeSub === 'dispatch'"
            :key="`dispatch-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <ReportView
            v-else-if="activeSub === 'report'"
            :key="`report-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <BarcodeView
            v-else-if="activeSub === 'barcode'"
            :key="`barcode-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <WipView
            v-else-if="activeSub === 'wip'"
            :key="`wip-${refreshKey}`"
          />
          <AndonView
            v-else-if="activeSub === 'andon'"
            :key="`andon-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <BoardView
            v-else
            :key="`board-${refreshKey}`"
          />
        </template>

        <template v-else-if="activeModule === 'quality'">
          <InspectionView
            v-if="activeSub === 'inspection'"
            :key="`inspection-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <SamplingView
            v-else-if="activeSub === 'sampling'"
            :key="`sampling-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <NcrView
            v-else-if="activeSub === 'ncr'"
            :key="`ncr-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <TraceView
            v-else-if="activeSub === 'trace'"
            :key="`trace-${refreshKey}`"
          />
          <SpcView
            v-else
            :key="`spc-${refreshKey}`"
          />
        </template>

        <template v-else-if="activeModule === 'equipment'">
          <AssetView
            v-if="activeSub === 'assets'"
            :key="`assets-${refreshKey}`"
          />
          <MaintenanceView
            v-else-if="activeSub === 'maintenance'"
            :key="`maintenance-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <RepairView
            v-else-if="activeSub === 'repair'"
            :key="`repair-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <SpareView
            v-else-if="activeSub === 'spare'"
            :key="`spare-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <OeeView
            v-else
            :key="`oee-${refreshKey}`"
          />
        </template>

        <template v-else>
          <CostStandardsView
            v-if="activeSub === 'standards'"
            :key="`cost-standards-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <CostRollupView
            v-else-if="activeSub === 'rollup'"
            :key="`cost-rollup-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <CostCollectView
            v-else-if="activeSub === 'collect'"
            :key="`cost-collect-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <CostSettleView
            v-else-if="activeSub === 'settle'"
            :key="`cost-settle-${refreshKey}`"
            :permission-set="permissionSet"
          />
          <CostVarianceView
            v-else-if="activeSub === 'variance'"
            :key="`cost-variance-${refreshKey}`"
          />
          <CostRestorationView
            v-else
            :key="`cost-restoration-${refreshKey}`"
          />
        </template>

        <footer class="mom-app-foot">
          <span>
            权限口径：<code>mom:bom:*</code> · <code>mom:plan:*</code> ·
            <code>mom:execution:*</code> · <code>mom:quality:*</code> · <code>mom:equipment:*</code> ·
            <code>mom:cost:*</code>
          </span>
          <span>数据模式：{{ mockEnabled ? '演示数据（右上角可切换真实接口）' : '真实接口 /api/mom/**' }}</span>
        </footer>
      </main>
    </div>

    <BomDetailDrawer
      v-if="detailBomId"
      :bom-id="detailBomId"
      :permission-set="permissionSet"
      @close="detailBomId = ''"
      @go-routing="goRouting"
      @create-ecn="createEcnFromBom"
    />

    <div v-if="toast" class="mom-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
