<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import AppHeader from './components/AppHeader.vue'
import DashboardView from './components/DashboardView.vue'
import SalaryProfileView from './components/SalaryProfileView.vue'
import ConfigView from './components/ConfigView.vue'
import PayrollWizardView from './components/PayrollWizardView.vue'
import PayrollTableView from './components/PayrollTableView.vue'
import PayslipView from './components/PayslipView.vue'
import TaxView from './components/TaxView.vue'
import BankExportView from './components/BankExportView.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import {
  DEFAULT_PERIOD,
  DEPARTMENTS,
  NAV_GROUPS,
  PAY_PERMISSIONS,
  PERSONAS
} from './constants'
import {
  createPermissionSet,
  findPersona,
  personaByPermissions,
  resolveViewMode
} from './permissions'
import { monthLabel, today } from './format'

const props = defineProps({
  token: { type: String, default: '' },
  apiBase: { type: String, default: '' },
  tenantId: { type: String, default: '' },
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  employeeId: { type: String, default: '' },
  permissions: { type: Array, default: () => [] },
  roles: { type: Array, default: () => [] },
  mock: { type: null, default: null }
})

const PAGE_META = {
  dashboard: {
    kicker: 'PAYROLL OVERVIEW',
    title: '薪酬看板',
    desc: '本月应发、实发、计薪人数、个人所得税与社保公积金一屏掌握，并联动算薪进度、部门分布与发放风险。'
  },
  profiles: {
    kicker: 'SALARY PROFILE',
    title: '员工薪资档案',
    desc: '按部门与状态检索员工薪资构成、社保公积金基数、专项附加扣除与工资卡信息，支持档案详情查看与编辑。'
  },
  config: {
    kicker: 'PAYROLL MASTER DATA',
    title: '薪资项目与社保配置',
    desc: '维护收入项、扣款项的计算规则与启停状态，以及参保地区、缴费基数上下限与各险种单位/个人比例。'
  },
  wizard: {
    kicker: 'PAYROLL RUN WIZARD',
    title: '算薪向导',
    desc: '选择计薪期间、校验人员与银行卡、执行试算、提交审批并锁定本期，全流程留痕可追溯。'
  },
  payroll: {
    kicker: 'PAYROLL REGISTER',
    title: '工资表',
    desc: '按部门与员工查看应发、社保公积金、个人所得税、其他扣款与实发金额，锁定后作为银行代发依据。'
  },
  payslips: {
    kicker: 'PAYSLIP',
    title: '工资条',
    desc: '员工自助查看本人工资条，HR 可按员工查看并导出；工资条在薪酬批次锁定后生成。'
  },
  tax: {
    kicker: 'INDIVIDUAL INCOME TAX',
    title: '个税明细',
    desc: '按累计预扣法展示累计收入、减除费用、专项附加扣除、适用税率与本期应补（退）税额。'
  },
  bank: {
    kicker: 'BANK PAYMENT',
    title: '银行代发',
    desc: '生成并追溯银行代发文件，核对代发人数、金额与异常账户，发放结果同步工资条状态。'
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

const personaLocked = basePermissions.value.some(item => item.startsWith('pay:'))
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
const selfService = computed(() => viewMode.value === 'self')

const client = computed(() =>
  createApi({
    token: props.token,
    apiBase: props.apiBase,
    mock: mockEnabled.value
  })
)

const navGroups = computed(() => {
  if (selfService.value) {
    return [
      {
        key: 'self',
        label: '员工自助',
        tabs: [{ key: 'payslips', label: '我的工资条', icon: '条', permission: PAY_PERMISSIONS.PAYSLIP_READ }]
      }
    ]
  }
  return NAV_GROUPS.map(group => ({
    ...group,
    tabs: group.tabs.filter(tab => permissionSet.value.has(tab.permission))
  })).filter(group => group.tabs.length)
})

const allowedTabs = computed(() => navGroups.value.flatMap(group => group.tabs.map(tab => tab.key)))
const initialTab = readParam('tab')
const activeTab = ref(
  allowedTabs.value.includes(initialTab)
    ? initialTab
    : (allowedTabs.value.includes('dashboard') ? 'dashboard' : (allowedTabs.value[0] || 'payslips'))
)

const currentPeriod = ref(
  /^\d{4}-\d{2}$/.test(readParam('period')) ? readParam('period') : DEFAULT_PERIOD
)

const periods = ref([])
const directory = ref([])
const departments = ref(DEPARTMENTS)

const dashboard = reactive({ data: null, loading: false, error: '' })
const employees = reactive({
  items: [], total: 0, page: 1, size: 10, summary: null, loading: false, error: '',
  filters: { keyword: '', department: '', status: '' }
})
const config = reactive({ items: [], social: null, loading: false, error: '' })
const wizard = reactive({
  run: null, rows: [], checks: [], loading: false, error: '',
  actionLoading: false, actionError: '', actionNotice: ''
})
const payroll = reactive({
  run: null, rows: [], loading: false, error: '', filters: { department: 'ALL', keyword: '' }
})
const payslips = reactive({
  items: [], selected: null, employeeId: '', loading: false, error: '',
  exporting: false, actionNotice: '', actionError: ''
})
const tax = reactive({
  employeeId: '', items: [], summary: null, months: [], selectedEmployee: null,
  loading: false, error: ''
})
const bank = reactive({
  batches: [], loading: false, error: '', generating: false, downloadingId: '',
  actionNotice: '', actionError: ''
})

const toast = ref('')
let toastTimer = null

const currentPage = computed(() => PAGE_META[activeTab.value] || PAGE_META.dashboard)
const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  return mockEnabled.value && personaKey.value ? `${findPersona(personaKey.value).label}视图` : ''
})

const selfEmployee = computed(() => {
  if (props.employeeId) {
    const matched = directory.value.find(item =>
      item.employeeId === props.employeeId || item.id === props.employeeId)
    if (matched) {
      return matched
    }
  }
  if (props.userName) {
    const matched = directory.value.find(item => item.name === props.userName)
    if (matched) {
      return matched
    }
  }
  return null
})
const selfEmployeeId = computed(() =>
  props.employeeId || selfEmployee.value?.employeeId || '')

// 工资条与个税按 HCM 员工 ID 过滤，薪资档案的 id 是档案 ID，因此单独构造员工下拉
const employeeOptions = computed(() =>
  directory.value.map(item => ({
    id: item.employeeId || item.id,
    name: item.name,
    department: item.department
  })))

const wizardChecks = computed(() =>
  wizard.checks.length ? wizard.checks : (dashboard.data?.checks || [])
)

const bankTotals = computed(() => {
  if (dashboard.data?.period === currentPeriod.value) {
    return {
      headcount: dashboard.data.totals.headcount,
      net: dashboard.data.totals.net,
      invalidCount: dashboard.data.bank?.invalidCount || 0
    }
  }
  if (payroll.rows.length && payroll.run?.period === currentPeriod.value) {
    return {
      headcount: payroll.rows.length,
      net: payroll.rows.reduce((sum, row) => sum + Number(row.net || 0), 0),
      invalidCount: payroll.rows.filter(row => row.accountStatus !== 'VALID').length
    }
  }
  return { headcount: 0, net: 0, invalidCount: 0 }
})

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

function downloadFile(file) {
  if (!file?.content) {
    return
  }
  const blob = new Blob([file.content], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = file.fileName || 'export.csv'
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 0)
}

async function loadPeriods() {
  try {
    const data = await client.value.payrollPeriods()
    periods.value = data
    if (data.length && !data.some(item => item.period === currentPeriod.value)) {
      currentPeriod.value = data[0].period
    }
  } catch {
    periods.value = []
  }
}

async function loadDirectory() {
  // 员工自助没有 pay:read 权限，员工与薪资档案列表由后端拒绝，这里直接跳过
  if (selfService.value) {
    directory.value = []
    return
  }
  try {
    const data = await client.value.employees({ page: 1, size: 100 })
    directory.value = data.items
    if (data.items.length) {
      departments.value = Array.from(
        new Map(data.items.map(item => [item.departmentId || item.department, {
          id: item.departmentId || item.department,
          name: item.department
        }])).values()
      )
    }
  } catch {
    directory.value = []
  }
}

async function loadDashboard() {
  dashboard.loading = true
  dashboard.error = ''
  try {
    dashboard.data = await client.value.dashboard(currentPeriod.value)
  } catch (e) {
    dashboard.data = null
    dashboard.error = e.message || '薪酬看板加载失败'
  } finally {
    dashboard.loading = false
  }
}

async function loadEmployees(page = employees.page) {
  employees.loading = true
  employees.error = ''
  try {
    const data = await client.value.employees({
      ...employees.filters,
      page,
      size: employees.size
    })
    employees.items = data.items
    employees.total = data.total
    employees.page = data.page
    employees.summary = data.summary
  } catch (e) {
    employees.error = e.message || '员工薪资档案加载失败'
  } finally {
    employees.loading = false
  }
}

async function loadConfig() {
  config.loading = true
  config.error = ''
  try {
    const [items, social] = await Promise.all([
      client.value.salaryItems(),
      client.value.socialConfig()
    ])
    config.items = items
    config.social = social
  } catch (e) {
    config.error = e.message || '薪资配置加载失败'
  } finally {
    config.loading = false
  }
}

async function loadWizard() {
  wizard.loading = true
  wizard.error = ''
  wizard.actionError = ''
  wizard.actionNotice = ''
  try {
    const runs = await client.value.payrollRuns(currentPeriod.value)
    const run = runs.find(item => item.period === currentPeriod.value) || runs[0] || null
    if (!run) {
      wizard.run = null
      wizard.rows = []
      return
    }
    const data = await client.value.payrollRows(run.id, {})
    wizard.run = data.run || run
    wizard.rows = data.items
  } catch (e) {
    wizard.run = null
    wizard.rows = []
    wizard.error = e.message || '算薪批次加载失败'
  } finally {
    wizard.loading = false
  }
}

async function loadPayroll(filters = payroll.filters) {
  payroll.loading = true
  payroll.error = ''
  payroll.filters = { ...filters }
  try {
    const runs = await client.value.payrollRuns(currentPeriod.value)
    const run = runs.find(item => item.period === currentPeriod.value) || runs[0] || null
    if (!run) {
      payroll.run = null
      payroll.rows = []
      return
    }
    const data = await client.value.payrollRows(run.id, payroll.filters)
    payroll.run = data.run || run
    payroll.rows = data.items
  } catch (e) {
    payroll.run = null
    payroll.rows = []
    payroll.error = e.message || '工资表加载失败'
  } finally {
    payroll.loading = false
  }
}

async function selectPayslip(item) {
  if (!item) {
    payslips.selected = null
    return
  }
  if (item.earnings && item.earnings.length) {
    payslips.selected = item
    return
  }
  try {
    payslips.selected = await client.value.payslip(item.id, { period: currentPeriod.value })
  } catch (e) {
    payslips.selected = item
    payslips.actionError = e.message || '工资条详情加载失败'
  }
}

async function loadPayslips(employeeId = '') {
  payslips.loading = true
  payslips.error = ''
  payslips.actionError = ''
  payslips.actionNotice = ''
  if (!selfService.value) {
    payslips.employeeId = employeeId
  }
  // 员工自助的本人范围由 /api/pay/payslips 服务端强制，前端不再回退到全员工资条
  try {
    const items = await client.value.payslips({
      period: currentPeriod.value,
      employeeId: selfService.value ? selfEmployeeId.value : employeeId
    })
    payslips.items = items
    if (!items.length) {
      payslips.selected = null
      return
    }
    const matched = payslips.selected && items.find(item => item.id === payslips.selected.id)
    await selectPayslip(matched || items[0])
  } catch (e) {
    payslips.items = []
    payslips.selected = null
    payslips.error = e.message || '工资条加载失败'
  } finally {
    payslips.loading = false
  }
}

async function loadTax() {
  tax.loading = true
  tax.error = ''
  try {
    const base = await client.value.taxDetails({ period: currentPeriod.value })
    const employeeId = tax.employeeId || base.items[0]?.employeeId || ''
    let detail = null
    if (employeeId) {
      detail = await client.value.taxDetails({
        period: currentPeriod.value,
        employeeId
      })
    }
    tax.employeeId = employeeId
    tax.items = base.items
    tax.summary = base.summary
    tax.months = detail?.months || []
    tax.selectedEmployee = detail?.employee ||
      base.items.find(item => item.employeeId === employeeId) ||
      null
  } catch (e) {
    tax.items = []
    tax.summary = null
    tax.months = []
    tax.error = e.message || '个税明细加载失败'
  } finally {
    tax.loading = false
  }
}

async function loadBank() {
  bank.loading = true
  bank.error = ''
  bank.actionError = ''
  bank.actionNotice = ''
  try {
    bank.batches = await client.value.bankBatches('')
  } catch (e) {
    bank.batches = []
    bank.error = e.message || '银行代发批次加载失败'
  } finally {
    bank.loading = false
  }
}

function loadTab(key) {
  if (key === 'dashboard') {
    return loadDashboard()
  }
  if (key === 'profiles') {
    return loadEmployees(1)
  }
  if (key === 'config') {
    return loadConfig()
  }
  if (key === 'wizard') {
    return loadWizard()
  }
  if (key === 'payroll') {
    return loadPayroll()
  }
  if (key === 'payslips') {
    return loadPayslips(payslips.employeeId)
  }
  if (key === 'tax') {
    return loadTax()
  }
  if (key === 'bank') {
    return loadBank()
  }
  return null
}

function switchTab(key) {
  if (!allowedTabs.value.includes(key)) {
    return
  }
  activeTab.value = key
  loadTab(key)
}

function changePeriod(period) {
  if (!period || period === currentPeriod.value) {
    return
  }
  currentPeriod.value = period
  loadTab(activeTab.value)
  if (activeTab.value !== 'dashboard') {
    loadDashboard()
  }
}

function searchEmployees(filters) {
  employees.filters = { ...filters }
  loadEmployees(1)
}

function resetEmployees() {
  employees.filters = { keyword: '', department: '', status: '' }
  loadEmployees(1)
}

async function saveSalary(id, body) {
  const updated = await client.value.updateSalary(id, body)
  await Promise.all([loadEmployees(employees.page), loadDirectory(), loadDashboard()])
  return updated
}

async function saveSalaryItem(id, body) {
  const updated = await client.value.updateSalaryItem(id, body)
  await loadConfig()
  return updated
}

async function createSalaryItem(body) {
  const created = await client.value.createSalaryItem(body)
  await loadConfig()
  return created
}

async function saveSocial(body) {
  const updated = await client.value.updateSocialConfig(body)
  config.social = updated
  return updated
}

const ACTION_MESSAGES = {
  calculate: '薪酬试算完成，应发与实发已按最新档案重算',
  submit: '已提交薪酬审批，等待薪酬经理处理',
  approve: '审批通过，可锁定本期薪酬',
  lock: '本期薪酬已锁定，工资条已发放，可生成银行代发文件'
}

async function handleWizardAction(action, payload = {}) {
  wizard.actionLoading = true
  wizard.actionError = ''
  wizard.actionNotice = ''
  try {
    if (action === 'create') {
      await client.value.createPayrollRun(currentPeriod.value)
      await loadWizard()
      wizard.actionNotice = `${monthLabel(currentPeriod.value)} 算薪批次已创建`
    } else {
      const result = await client.value.payrollAction(wizard.run.id, action, payload)
      if (result.run) {
        wizard.run = result.run
      }
      if (result.checks.length) {
        wizard.checks = result.checks
      }
      if (result.rows.length) {
        wizard.rows = result.rows
      }
      wizard.actionNotice = ACTION_MESSAGES[action] || '算薪操作已完成'
    }
    await loadDashboard()
    if (activeTab.value === 'payroll') {
      await loadPayroll()
    }
    if (['approve', 'lock'].includes(action)) {
      await loadPeriods()
      await loadPayslips(payslips.employeeId)
    }
  } catch (e) {
    wizard.actionError = e.message || '算薪操作失败'
  } finally {
    wizard.actionLoading = false
  }
}

async function selectTaxEmployee(employeeId) {
  tax.employeeId = employeeId
  await loadTax()
}

async function exportPayslips(employeeId = '') {
  payslips.exporting = true
  payslips.actionError = ''
  payslips.actionNotice = ''
  try {
    const id = employeeId || (selfService.value ? selfEmployeeId.value : payslips.employeeId)
    const file = await client.value.exportPayslips({
      period: currentPeriod.value,
      employeeId: id
    })
    downloadFile(file)
    payslips.actionNotice = `已导出 ${file.fileName}`
  } catch (e) {
    payslips.actionError = e.message || '工资条导出失败'
  } finally {
    payslips.exporting = false
  }
}

async function generateBank(payload) {
  bank.generating = true
  bank.actionError = ''
  bank.actionNotice = ''
  try {
    const batch = await client.value.createBankBatch(payload.period || currentPeriod.value, payload.bank)
    await loadBank()
    bank.actionNotice = `已生成 ${batch.fileName}，包含 ${batch.accountCount} 个账户`
  } catch (e) {
    bank.actionError = e.message || '代发文件生成失败'
  } finally {
    bank.generating = false
  }
}

async function downloadBank(batch) {
  bank.downloadingId = batch.id
  bank.actionError = ''
  bank.actionNotice = ''
  try {
    const file = await client.value.downloadBankFile(batch.id, batch.fileName)
    downloadFile(file)
    bank.actionNotice = `已下载 ${file.fileName}`
  } catch (e) {
    bank.actionError = e.message || '代发文件下载失败'
  } finally {
    bank.downloadingId = ''
  }
}

function refreshCurrent() {
  if (activeTab.value !== 'dashboard') {
    loadDashboard()
  }
  loadTab(activeTab.value)
}

function resetState() {
  dashboard.data = null
  dashboard.error = ''
  employees.items = []
  employees.total = 0
  employees.page = 1
  employees.error = ''
  config.items = []
  config.social = null
  config.error = ''
  wizard.run = null
  wizard.rows = []
  wizard.checks = []
  wizard.error = ''
  payroll.run = null
  payroll.rows = []
  payroll.error = ''
  payslips.items = []
  payslips.selected = null
  payslips.employeeId = ''
  payslips.error = ''
  tax.employeeId = ''
  tax.items = []
  tax.months = []
  tax.selectedEmployee = null
  tax.error = ''
  bank.batches = []
  bank.error = ''
}

async function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  resetState()
  if (!allowedTabs.value.includes(activeTab.value)) {
    activeTab.value = allowedTabs.value[0] || 'dashboard'
  }
  await loadPeriods()
  await loadDirectory()
  if (denied.value) {
    return
  }
  await loadDashboard()
  await loadTab(activeTab.value)
  showToast(
    mockEnabled.value
      ? '已切换到演示数据'
      : '已切换到真实接口 /api/pay/**，请确认网关与薪酬服务已就绪'
  )
}

async function changePersona(key) {
  personaKey.value = key
  resetState()
  if (!allowedTabs.value.includes(activeTab.value)) {
    activeTab.value = allowedTabs.value[0] || 'payslips'
  }
  await loadPeriods()
  await loadDirectory()
  await loadDashboard()
  await loadTab(activeTab.value)
  showToast(`已切换到「${findPersona(key).label}」视角（演示）`)
}

onMounted(async () => {
  if (denied.value) {
    return
  }
  await Promise.all([loadPeriods(), loadDirectory()])
  if (selfService.value) {
    await loadPayslips('')
    return
  }
  await loadDashboard()
  if (activeTab.value !== 'dashboard') {
    await loadTab(activeTab.value)
  }
})

onBeforeUnmount(() => {
  clearTimeout(toastTimer)
})
</script>

<template>
  <div class="pay-app">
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

    <div v-if="denied" class="pay-main">
      <div class="pay-card pay-denied">
        <h3>无薪酬与个税访问权限</h3>
        <p class="pay-muted">
          当前账号缺少 <code>pay:read</code> 或 <code>pay:payslip:read</code> 权限，无法查看薪酬看板、工资表与工资条。
          请联系租户管理员在角色中授予丰麟云人力·薪酬与个税权限。
        </p>
        <button class="pay-btn primary" type="button" style="margin-top: 16px;" @click="refreshCurrent">
          重新检查权限
        </button>
      </div>
    </div>

    <div v-else class="pay-shell">
      <aside class="pay-side" aria-label="薪酬与个税导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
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

        <div v-for="group in navGroups" :key="group.key" class="pay-nav-group">
          <span class="pay-nav-label">{{ group.label }}</span>
          <button
            v-for="tab in group.tabs"
            :key="tab.key"
            class="pay-nav-item"
            :class="{ active: activeTab === tab.key }"
            type="button"
            @click="switchTab(tab.key)"
          >
            <span class="pay-nav-icon" aria-hidden="true">{{ tab.icon }}</span>
            {{ tab.label }}
          </button>
        </div>
        <div class="pay-side-foot">
          <strong>薪酬与个税 · 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          期间 {{ monthLabel(currentPeriod) }} · 权限 {{ effectivePermissions.length }} 项
        </div>
      </aside>

      <main class="pay-main">
        <header class="pay-page-head">
          <div>
            <div class="pay-page-title">
              <span class="pay-kicker">{{ currentPage.kicker }}</span>
              <h1>{{ currentPage.title }}</h1>
            </div>
            <p class="pay-page-desc">{{ currentPage.desc }}</p>
          </div>
          <div class="pay-page-actions">
            <span class="pay-muted" style="font-size: 11.5px;">薪酬档案 {{ today() }} · 租户级隔离</span>
            <button class="pay-btn small" type="button" @click="refreshCurrent">刷新</button>
          </div>
        </header>

        <DashboardView
          v-if="activeTab === 'dashboard'"
          :overview="dashboard.data"
          :loading="dashboard.loading"
          :error="dashboard.error"
          :period="currentPeriod"
          @retry="loadDashboard"
          @navigate="switchTab"
        />

        <SalaryProfileView
          v-else-if="activeTab === 'profiles'"
          :items="employees.items"
          :total="employees.total"
          :page="employees.page"
          :size="employees.size"
          :loading="employees.loading"
          :error="employees.error"
          :filters="employees.filters"
          :departments="departments"
          :summary="employees.summary"
          :can-write="can(PAY_PERMISSIONS.SALARY_WRITE)"
          :save-handler="saveSalary"
          @search="searchEmployees"
          @reset="resetEmployees"
          @page-change="loadEmployees"
          @retry="loadEmployees(employees.page)"
          @saved="showToast(`${$event.name} 薪资档案已更新`)"
        />

        <ConfigView
          v-else-if="activeTab === 'config'"
          :items="config.items"
          :social="config.social"
          :loading="config.loading"
          :error="config.error"
          :can-write="can(PAY_PERMISSIONS.SALARY_WRITE)"
          :save-item-handler="saveSalaryItem"
          :create-item-handler="createSalaryItem"
          :save-social-handler="saveSocial"
          @retry="loadConfig"
          @saved="showToast('薪资配置已保存')"
        />

        <PayrollWizardView
          v-else-if="activeTab === 'wizard'"
          :periods="periods"
          :period="currentPeriod"
          :run="wizard.run"
          :rows="wizard.rows"
          :checks="wizardChecks"
          :loading="wizard.loading"
          :error="wizard.error"
          :action-loading="wizard.actionLoading"
          :action-error="wizard.actionError"
          :action-notice="wizard.actionNotice"
          :can-run="can(PAY_PERMISSIONS.PAYROLL_RUN)"
          :can-approve="can(PAY_PERMISSIONS.PAYROLL_APPROVE)"
          :approver-name="userName"
          @retry="loadWizard"
          @period-change="changePeriod"
          @action="handleWizardAction"
        />

        <PayrollTableView
          v-else-if="activeTab === 'payroll'"
          :rows="payroll.rows"
          :run="payroll.run"
          :loading="payroll.loading"
          :error="payroll.error"
          :departments="departments"
          :filters="payroll.filters"
          :period="currentPeriod"
          @search="loadPayroll"
          @retry="loadPayroll()"
        />

        <PayslipView
          v-else-if="activeTab === 'payslips'"
          :payslips="payslips.items"
          :selected="payslips.selected"
          :loading="payslips.loading"
          :error="payslips.error"
          :period="currentPeriod"
          :periods="periods"
          :employee-id="payslips.employeeId"
          :employee-options="employeeOptions"
          :is-self-service="selfService"
          :can-export="can(PAY_PERMISSIONS.PAYSLIP_READ)"
          :exporting="payslips.exporting"
          :action-notice="payslips.actionNotice"
          :action-error="payslips.actionError"
          @period-change="changePeriod"
          @employee-change="loadPayslips"
          @select="selectPayslip"
          @export="exportPayslips"
          @retry="loadPayslips(payslips.employeeId)"
        />

        <TaxView
          v-else-if="activeTab === 'tax'"
          :items="tax.items"
          :summary="tax.summary"
          :months="tax.months"
          :selected-employee="tax.selectedEmployee"
          :period="currentPeriod"
          :periods="periods"
          :loading="tax.loading"
          :error="tax.error"
          @period-change="changePeriod"
          @select-employee="selectTaxEmployee"
          @retry="loadTax"
        />

        <BankExportView
          v-else-if="activeTab === 'bank'"
          :batches="bank.batches"
          :period="currentPeriod"
          :periods="periods"
          :totals="bankTotals"
          :loading="bank.loading"
          :error="bank.error"
          :generating="bank.generating"
          :downloading-id="bank.downloadingId"
          :can-generate="can(PAY_PERMISSIONS.PAYROLL_APPROVE)"
          :action-notice="bank.actionNotice"
          :action-error="bank.actionError"
          @period-change="changePeriod"
          @generate="generateBank"
          @download="downloadBank"
          @retry="loadBank"
        />
      </main>
    </div>

    <div v-if="toast" class="pay-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
