<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import OverviewView from './components/OverviewView.vue'
import PatientView from './components/PatientView.vue'
import RegistrationView from './components/RegistrationView.vue'
import VisitView from './components/VisitView.vue'
import EmrView from './components/EmrView.vue'
import ResultsView from './components/ResultsView.vue'
import ChargeView from './components/ChargeView.vue'
import InsuranceView from './components/InsuranceView.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import { NAV_GROUPS, PERSONAS, TABS } from './constants'
import {
  createPermissionSet,
  findPersona,
  personaByPermissions,
  resolveViewMode,
  visibleTabs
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
  campuses: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  mock: { type: null, default: null }
})

const PAGE_META = {
  overview: {
    kicker: 'OUTPATIENT OVERVIEW',
    title: '诊疗总览',
    desc: '今日号源、候诊与收费脉络一屏掌握，按角色进入建档、挂号、接诊、收费与医保结算。'
  },
  patient: {
    kicker: 'EMPI · PATIENT INDEX',
    title: '患者主索引',
    desc: '按姓名、患者号检索主索引，建档前自动查重，重复记录可合并与回滚拆分，就诊时间线完整留痕。'
  },
  registration: {
    kicker: 'SCHEDULE & REGISTRATION',
    title: '号源与挂号',
    desc: '号源看板按院区、科室与日期查询，发布或停诊；挂号台完成选号、挂号、收费提示、签到与退号。'
  },
  visit: {
    kicker: 'QUEUE & ENCOUNTER',
    title: '就诊与叫号',
    desc: '分诊叫号、过号与完成，接诊、转诊与结束就诊；结束前以清单形式拦截未提交医嘱与未签名病历。'
  },
  emr: {
    kicker: 'ORDER & EMR',
    title: '医嘱与病历',
    desc: '单次就诊内完成开医嘱、提交、执行与停嘱，撰写门诊病历、签名与修订，操作全程版本留痕。'
  },
  results: {
    kicker: 'LIS & PACS RESULTS',
    title: '检验与影像',
    desc: '按患者时间线查看检验结果与影像报告，异常值高亮；连接器未就绪时支持手工回写结果。'
  },
  charge: {
    kicker: 'MEDICAL CHARGE',
    title: '医疗收费',
    desc: '待收费明细试算、自费与医保分段、混合支付、退费审批、票据与日结，金额明细可追溯。'
  },
  insurance: {
    kicker: 'INSURANCE SETTLEMENT',
    title: '医保结算',
    desc: '基金、个人账户、自付与自费四色分段，正式结算、申报批次、回款登记与差异处理、目录与 DRG 模拟。'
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

// 令牌过期/版本失效后置位：本地立即收起全部操作入口，等待壳层重新登录
const sessionExpired = ref(false)

const mockEnabled = ref(
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled(Boolean(props.token))
)

const personaLocked = computed(
  () =>
    !mockEnabled.value &&
    basePermissions.value.some(
      item => item.startsWith('cln:') || item.startsWith('fin:medical:')
    )
)
const personaKey = ref(
  mockEnabled.value ? 'admin' : personaLocked.value ? personaByPermissions(basePermissions.value).key : ''
)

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

const client = computed(() =>
  createApi({
    token: props.token,
    apiBase: props.apiBase,
    tenantId: props.tenantId,
    mock: mockEnabled.value,
    onAuthError: () => {
      sessionExpired.value = true
    }
  })
)

const navGroups = computed(() => {
  const allowed = new Set(visibleTabs(effectivePermissions.value).map(tab => tab.key))
  return NAV_GROUPS.map(group => ({
    ...group,
    tabs: group.tabs.filter(tab => allowed.has(tab.key))
  })).filter(group => group.tabs.length)
})

const allowedTabs = computed(() => navGroups.value.flatMap(group => group.tabs.map(tab => tab.key)))

const initialTab = readParam('tab')
const activeTab = ref(
  allowedTabs.value.includes(initialTab) ? initialTab : allowedTabs.value[0] || 'overview'
)

const focus = reactive({ tab: '', visitId: '', patientId: '', chargeId: '', nonce: 0 })

// 院区、科室与医生全部来自号源/就诊数据或工作台上下文，页面不写死
const org = reactive({
  campuses: [],
  departments: [],
  doctors: [],
  loading: false,
  error: ''
})

const toast = ref('')
let toastTimer = null

const currentPage = computed(() => PAGE_META[activeTab.value] || PAGE_META.overview)
const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  return mockEnabled.value && personaKey.value ? `${findPersona(personaKey.value).label}视图` : ''
})

function can(permission) {
  return permissionSet.value.has(permission)
}

function canAny(list) {
  return permissionSet.value.anyOf(list)
}

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

function addOption(list, id, name, extra = {}) {
  if (!id) {
    return
  }
  const existing = list.find(item => item.id === id)
  if (existing) {
    if (!existing.name && name) {
      existing.name = name
    }
    return
  }
  list.push({ id, name: name || id, ...extra })
}

function applyOrgContext(data = {}) {
  org.campuses = []
  org.departments = []
  org.doctors = []
  ;(Array.isArray(props.campuses) ? props.campuses : []).forEach(item =>
    addOption(org.campuses, item.campusId || item.id, item.name || item.label)
  )
  ;(Array.isArray(props.departments) ? props.departments : []).forEach(item =>
    addOption(
      org.departments,
      item.departmentId || item.id,
      item.name || item.label,
      { campusId: item.campusId || '' }
    )
  )
  const items = data.items || []
  items.forEach(slot => {
    addOption(org.campuses, slot.campusId, slot.campusName)
    addOption(org.departments, slot.departmentId, slot.departmentName, {
      campusId: slot.campusId
    })
    addOption(org.doctors, slot.doctorId, slot.doctorName, {
      departmentId: slot.departmentId
    })
  })
}

async function loadOrg() {
  org.loading = true
  org.error = ''
  try {
    const page = await client.value.listSlots({ slotDate: today(), size: 100 })
    applyOrgContext(page)
    // 组织字典（院区/科室/医生）优先补全：新租户当天无号源时也能从字典选择，避免手填标识
    try {
      const options = await client.value.orgOptions()
      ;(options?.campuses || []).forEach(item =>
        addOption(org.campuses, item.id, item.name)
      )
      ;(options?.departments || []).forEach(item =>
        addOption(org.departments, item.id, item.name, { campusId: item.campusId || '' })
      )
      ;(options?.doctors || []).forEach(item =>
        addOption(org.doctors, item.id, item.name, { departmentId: item.departmentId || '' })
      )
    } catch {
      // 字典接口不可用时仍保留号源聚合出的选项与 props 注入
    }
  } catch (error) {
    applyOrgContext({})
    org.error = error.message || '院区与科室上下文加载失败'
  } finally {
    org.loading = false
  }
}

function setTab(key) {
  if (!allowedTabs.value.includes(key)) {
    return
  }
  activeTab.value = key
}

function navigate(key, payload = {}) {
  if (!allowedTabs.value.includes(key)) {
    return
  }
  activeTab.value = key
  focus.tab = key
  focus.visitId = payload.visitId || ''
  focus.patientId = payload.patientId || ''
  focus.chargeId = payload.chargeId || ''
  focus.nonce += 1
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  if (!allowedTabs.value.includes(activeTab.value)) {
    activeTab.value = allowedTabs.value[0] || 'overview'
  }
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  loadOrg()
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/cln/**、/api/fin/medical/**，请确认网关已就绪'
  )
}

watch(
  () => activeTab.value,
  key => {
    if (key === 'charge' || key === 'insurance') {
      loadOrg()
    }
  }
)

onMounted(async () => {
  if (denied.value) {
    return
  }
  await loadOrg()
  if (initialTab && allowedTabs.value.includes(initialTab)) {
    setTab(initialTab)
  }
})
</script>

<template>
  <div class="cln-app">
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

    <div v-if="sessionExpired" class="cln-main">
      <div class="cln-card cln-denied">
        <h3>登录态已失效</h3>
        <p class="cln-muted">
          令牌已过期或账号角色变更导致令牌版本失效，本地会话已清理，挂号、接诊、收费等操作入口已收起。
          请返回工作台重新登录后再继续。
        </p>
      </div>
    </div>

    <div v-else-if="denied" class="cln-main">
      <div class="cln-card cln-denied">
        <h3>无医疗门诊访问权限</h3>
        <p class="cln-muted">
          当前账号缺少 <code>cln:*</code> 或 <code>fin:medical:*</code> 权限，无法进入患者主索引、挂号、
          就诊、医嘱、收费与医保结算。请联系租户管理员在角色中授予医疗权限点。
        </p>
      </div>
    </div>

    <div v-else class="cln-shell">
      <aside class="cln-side" aria-label="医疗门诊导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div v-for="group in navGroups" :key="group.key" class="cln-nav-group">
          <span class="cln-nav-label">{{ group.label }}</span>
          <button
            v-for="tab in group.tabs"
            :key="tab.key"
            class="cln-nav-item"
            :class="{ active: activeTab === tab.key }"
            type="button"
            @click="setTab(tab.key)"
          >
            <span class="cln-nav-icon" aria-hidden="true">{{ tab.icon }}</span>
            {{ tab.label }}
          </button>
        </div>
        <div class="cln-side-foot">
          <strong>医疗门诊 · 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          院区 {{ org.campuses.length }} · 科室 {{ org.departments.length }} · 权限
          {{ effectivePermissions.length }} 项
        </div>
      </aside>

      <main class="cln-main">
        <header class="cln-page-head">
          <div>
            <div class="cln-page-title">
              <span class="cln-kicker">{{ currentPage.kicker }}</span>
              <h1>{{ currentPage.title }}</h1>
            </div>
            <p class="cln-page-desc">{{ currentPage.desc }}</p>
          </div>
          <div class="cln-page-actions">
            <span class="cln-muted cln-date-chip">{{ today() }}</span>
            <span v-if="org.error" class="cln-tag warn" :title="org.error">组织上下文未就绪</span>
            <button class="cln-btn small" type="button" @click="loadOrg">刷新组织</button>
          </div>
        </header>

        <OverviewView
          v-if="activeTab === 'overview'"
          :client="client"
          :org="org"
          :can="can"
          :user-name="userName"
          @navigate="navigate"
          @notify="showToast"
        />

        <PatientView
          v-else-if="activeTab === 'patient'"
          :client="client"
          :can="can"
          :org="org"
          :focus="focus"
          @navigate="navigate"
          @notify="showToast"
          @refresh-org="loadOrg"
        />

        <RegistrationView
          v-else-if="activeTab === 'registration'"
          :client="client"
          :can="can"
          :org="org"
          :focus="focus"
          @navigate="navigate"
          @notify="showToast"
          @refresh-org="loadOrg"
        />

        <VisitView
          v-else-if="activeTab === 'visit'"
          :client="client"
          :can="can"
          :org="org"
          :focus="focus"
          @navigate="navigate"
          @notify="showToast"
          @refresh-org="loadOrg"
        />

        <EmrView
          v-else-if="activeTab === 'emr'"
          :client="client"
          :can="can"
          :org="org"
          :focus="focus"
          @navigate="navigate"
          @notify="showToast"
        />

        <ResultsView
          v-else-if="activeTab === 'results'"
          :client="client"
          :can="can"
          :focus="focus"
          @navigate="navigate"
          @notify="showToast"
        />

        <ChargeView
          v-else-if="activeTab === 'charge'"
          :client="client"
          :can="can"
          :org="org"
          :focus="focus"
          :user-name="userName"
          @navigate="navigate"
          @notify="showToast"
        />

        <InsuranceView
          v-else-if="activeTab === 'insurance'"
          :client="client"
          :can="can"
          :focus="focus"
          @navigate="navigate"
          @notify="showToast"
        />
      </main>
    </div>

    <div v-if="toast" class="cln-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
