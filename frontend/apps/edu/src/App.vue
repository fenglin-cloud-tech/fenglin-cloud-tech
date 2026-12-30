<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onMounted, provide, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import AdmissionFunnelView from './views/admission/AdmissionFunnelView.vue'
import AdmissionPlansView from './views/admission/AdmissionPlansView.vue'
import ApplicationsView from './views/admission/ApplicationsView.vue'
import AdmissionExamsView from './views/admission/AdmissionExamsView.vue'
import OffersView from './views/admission/OffersView.vue'
import EnrollmentsView from './views/admission/EnrollmentsView.vue'
import StudentRosterView from './views/student/StudentRosterView.vue'
import StudentChangesView from './views/student/StudentChangesView.vue'
import StudentRegisterView from './views/student/StudentRegisterView.vue'
import StudentStatsView from './views/student/StudentStatsView.vue'
import CoursesView from './views/academic/CoursesView.vue'
import TeachingPlansView from './views/academic/TeachingPlansView.vue'
import ClassesView from './views/academic/ClassesView.vue'
import ScheduleBoardView from './views/academic/ScheduleBoardView.vue'
import AcademicExamsView from './views/academic/AcademicExamsView.vue'
import FeeItemsView from './views/finance/FeeItemsView.vue'
import BillsView from './views/finance/BillsView.vue'
import BillBatchView from './views/finance/BillBatchView.vue'
import PaymentDeskView from './views/finance/PaymentDeskView.vue'
import DeductView from './views/finance/DeductView.vue'
import ReductionsView from './views/finance/ReductionsView.vue'
import RefundsView from './views/finance/RefundsView.vue'
import ArrearsView from './views/finance/ArrearsView.vue'
import InvoicesView from './views/finance/InvoicesView.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import { NAV_GROUPS, PAGE_META, PERSONAS, TABS, TAB_MAP } from './constants'
import { createMeta, absorbMeta } from './meta'
import { createPermissionSet, findPersona, personaFromPermissions, visibleTabs } from './permissions'

const props = defineProps({
  token: { type: String, default: '' },
  apiBase: { type: String, default: '' },
  tenantId: { type: String, default: '' },
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  permissions: { type: Array, default: () => [] },
  roles: { type: Array, default: () => [] },
  mock: { type: null, default: null },
  // 工作台注入的组织与学期：校区、学期、年级均不写死
  campuses: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  majors: { type: Array, default: () => [] },
  terms: { type: Array, default: () => [] },
  grades: { type: Array, default: () => [] },
  currentTerm: { type: String, default: '' },
  campusId: { type: String, default: '' }
})

const VIEWS = {
  'admission-funnel': AdmissionFunnelView,
  'admission-plans': AdmissionPlansView,
  'admission-applications': ApplicationsView,
  'admission-exams': AdmissionExamsView,
  'admission-offers': OffersView,
  'admission-enrollments': EnrollmentsView,
  'student-roster': StudentRosterView,
  'student-changes': StudentChangesView,
  'student-register': StudentRegisterView,
  'student-stats': StudentStatsView,
  'academic-courses': CoursesView,
  'academic-plans': TeachingPlansView,
  'academic-classes': ClassesView,
  'academic-schedule': ScheduleBoardView,
  'academic-exams': AcademicExamsView,
  'finance-fee-items': FeeItemsView,
  'finance-bills': BillsView,
  'finance-bill-batch': BillBatchView,
  'finance-payment': PaymentDeskView,
  'finance-deduct': DeductView,
  'finance-reductions': ReductionsView,
  'finance-refunds': RefundsView,
  'finance-arrears': ArrearsView,
  'finance-invoices': InvoicesView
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
const permissionLocked = computed(() => basePermissions.value.some(item =>
  item.startsWith('edu:') || item.startsWith('fin:education:')
))

const mockEnabled = ref(
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled(Boolean(props.token))
)

const personaKey = ref(
  permissionLocked.value
    ? personaFromPermissions(basePermissions.value).key
    : mockEnabled.value
      ? 'admin'
      : ''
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
const permissionSet = createPermissionSet(effectivePermissions.value)
const can = permission => permissionSet.has(permission)

const client = computed(() => createApi({
  token: props.token,
  apiBase: props.apiBase,
  tenantId: props.tenantId,
  mock: mockEnabled.value
}))

const meta = reactive(createMeta(props))
const filters = reactive({
  term: props.currentTerm || meta.currentTerm,
  campusId: props.campusId || ''
})

const visible = computed(() => visibleTabs(effectivePermissions.value))
const navGroups = computed(() => {
  const allowed = new Set(visible.value.map(tab => tab.key))
  return NAV_GROUPS.map(group => ({
    ...group,
    tabs: group.tabs.filter(tab => allowed.has(tab.key))
  })).filter(group => group.tabs.length)
})

const initialTab = readParam('tab')
const initialRv = readParam('rv')
function resolveInitialKey() {
  const direct = TABS.find(tab => tab.group === initialTab && (!initialRv || tab.rv === initialRv))
    || TABS.find(tab => tab.key === initialTab)
  if (direct && visible.value.some(tab => tab.key === direct.key)) {
    return direct.key
  }
  return visible.value[0]?.key || ''
}

const activeKey = ref(resolveInitialKey())
watch(visible, list => {
  if (!list.some(tab => tab.key === activeKey.value)) {
    activeKey.value = list[0]?.key || ''
  }
})

const activeTab = computed(() => TAB_MAP[activeKey.value] || null)
const activeView = computed(() => VIEWS[activeKey.value] || null)
const pageMeta = computed(() => PAGE_META[activeKey.value] || {
  kicker: 'FENGLIN EDU',
  title: '教育工作台',
  desc: '招生、学籍、教务与收费统一工作入口。'
})

const viewKey = computed(() => `${activeKey.value}|${filters.term}|${filters.campusId}`)
const showPersona = computed(() => mockEnabled.value && !permissionLocked.value)
const denied = computed(() => !visible.value.length)

const toasts = ref([])
let toastSeq = 0

function notify(message, type = 'ok') {
  if (!message) {
    return
  }
  toastSeq += 1
  const id = toastSeq
  toasts.value.push({ id, message, type })
  setTimeout(() => {
    toasts.value = toasts.value.filter(item => item.id !== id)
  }, 4200)
}

function describeError(error) {
  if (!error) {
    return '未知错误'
  }
  const parts = [error.message || '请求失败']
  if (error.code) {
    parts.push(`错误码 ${error.code}`)
  }
  if (error.requestId) {
    parts.push(`requestId ${error.requestId}`)
  }
  return parts.join(' · ')
}

function failToast(error) {
  notify(describeError(error), 'error')
}

function navigate(key) {
  if (!key || !VIEWS[key]) {
    return
  }
  activeKey.value = key
  const tab = TAB_MAP[key]
  if (typeof window !== 'undefined' && tab) {
    try {
      const url = new URL(window.location.href)
      url.searchParams.set('tab', tab.group)
      url.searchParams.set('rv', tab.rv)
      url.searchParams.set('term', filters.term)
      window.history.replaceState({}, '', url)
    } catch {
      // 忽略嵌入环境的地址限制
    }
  }
}

function absorb(records) {
  absorbMeta(meta, records)
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  if (mockEnabled.value && !permissionLocked.value && !personaKey.value) {
    personaKey.value = 'admin'
  }
  notify(mockEnabled.value ? '已切换到演示数据层（mock）' : '已切换到真实接口 /api/edu/**')
  bootstrap()
}

function changePersona(key) {
  if (!showPersona.value) {
    return
  }
  personaKey.value = key
  notify(`演示视角：${findPersona(key).label}`)
}

async function bootstrap() {
  try {
    const options = await client.value.metaOptions()
    if (options) {
      Object.assign(meta, createMeta(props, options))
      if (!props.currentTerm) {
        filters.term = meta.currentTerm
      }
    }
  } catch (error) {
    notify(`主数据加载失败：${describeError(error)}`, 'error')
  }
}

onMounted(() => {
  bootstrap()
  if (!filters.term) {
    filters.term = meta.currentTerm
  }
})

const context = {
  get api() {
    return client.value
  },
  meta,
  filters,
  can,
  notify,
  failToast,
  describeError,
  navigate,
  absorb,
  viewKey
}
provide('edu', context)
</script>

<template>
  <div class="edu-app">
    <div class="edu-shell">
      <aside class="edu-rail" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div class="edu-brand">
          <span class="edu-brand-seal" aria-hidden="true">教</span>
          <div class="edu-brand-text">
            <strong class="edu-brand-title">丰麟云教育</strong>
            <span class="edu-brand-sub">EDU · ADMISSION TO TUITION</span>
          </div>
        </div>

        <nav class="edu-nav" aria-label="教育工作台导航">
          <section v-for="group in navGroups" :key="group.key" class="edu-nav-group">
            <div class="edu-nav-head">
              <span class="edu-nav-seal">{{ group.seal }}</span>
              <span class="edu-nav-label">{{ group.label }}</span>
              <span class="edu-nav-caption">{{ group.caption }}</span>
            </div>
            <button
              v-for="tab in group.tabs"
              :key="tab.key"
              type="button"
              class="edu-nav-item"
              :class="{ 'is-active': tab.key === activeKey }"
              @click="navigate(tab.key)"
            >
              <span>{{ tab.label }}</span>
            </button>
          </section>
        </nav>

        <div class="edu-rail-foot">
          <strong>丰麟云枢 · 企业数字化中枢</strong>
          教育行业包 · 招生 / 学籍 / 教务 / 收费<br />
          数据范围：法人 → 校区 → 院系
        </div>
      </aside>

      <div class="edu-main">
        <AppHeader
          :tenant-name="tenantName"
          :user-name="userName"
          :mock="mockEnabled"
          :persona="personaKey"
          :show-persona="showPersona"
          :personas="PERSONAS"
          :term="filters.term"
          :campus-id="filters.campusId"
          :terms="meta.terms"
          :campuses="meta.campuses"
          :title="pageMeta.title"
          :kicker="pageMeta.kicker"
          :denied="denied"
          @toggle-mock="toggleMock"
          @persona-change="changePersona"
          @term-change="value => (filters.term = value)"
          @campus-change="value => (filters.campusId = value)"
        />

        <main class="edu-page">
          <template v-if="denied">
            <div class="edu-note is-danger">
              <div>
                <strong>当前账号没有教育行业包访问权限。</strong>
                需要 <code>edu:admission:read</code>、<code>edu:student:read</code>、
                <code>edu:academic:read</code> 或 <code>fin:education:read</code> 中任一权限。
              </div>
            </div>
          </template>
          <template v-else>
            <header class="edu-page-head">
              <div>
                <span class="edu-page-kicker">{{ pageMeta.kicker }}</span>
                <h1>{{ pageMeta.title }}</h1>
                <p>{{ pageMeta.desc }}</p>
              </div>
              <div class="edu-page-actions">
                <span class="edu-tag is-pine">学期 {{ filters.term || '未选择' }}</span>
                <span class="edu-tag">
                  校区 {{ filters.campusId
                    ? (meta.campuses.find(item => item.value === filters.campusId)?.label || filters.campusId)
                    : '全部' }}
                </span>
                <span class="edu-tag is-brass">{{ mockEnabled ? '演示数据' : '真实接口' }}</span>
              </div>
            </header>

            <div v-if="!mockEnabled && !meta.campuses.length" class="edu-note">
              <div>
                <strong>未分配院区，请联系管理员。</strong>
                当前账号的院区数据范围为空，校区下拉因此没有可选项，学籍/班级/招生计划等表单
                无法选择校区；请管理员在角色数据范围中分配院区后重新进入。
              </div>
            </div>

            <component :is="activeView" v-if="activeView" :key="viewKey" />
          </template>
        </main>
      </div>
    </div>

    <div class="edu-toast-wrap" aria-live="polite">
      <div
        v-for="item in toasts"
        :key="item.id"
        class="edu-toast"
        :class="{ 'is-error': item.type === 'error' }"
      >
        {{ item.message }}
      </div>
    </div>
  </div>
</template>
