<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import AppHeader from './components/AppHeader.vue'
import AccountsView from './components/AccountsView.vue'
import VouchersView from './components/VouchersView.vue'
import VoucherDetail from './components/VoucherDetail.vue'
import VoucherEditor from './components/VoucherEditor.vue'
import PeriodsView from './components/PeriodsView.vue'
import ReportsView from './components/ReportsView.vue'
import ArView from './ar/ArView.vue'
import ApView from './ap/ApView.vue'
import BudgetView from './budget/BudgetView.vue'
import TaxView from './tax/TaxView.vue'
import TravelView from './travel/TravelView.vue'
import TreasuryView from './treasury/TreasuryView.vue'
import ConsolidationView from './consolidation/ConsolidationView.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import {
  FIN_PERMISSIONS,
  createPermissionSet,
  findPersona,
  periodCloseState,
  personaByPermissions,
  resolveViewMode,
  voucherActionState
} from './permissions'
import { TABS, TAB_PERMISSION_LABELS } from './constants'
import { currentPeriod } from './format'

const props = defineProps({
  token: { type: String, default: '' },
  apiBase: { type: String, default: '' },
  tenantId: { type: String, default: '' },
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  permissions: { type: Array, default: () => [] },
  roles: { type: Array, default: () => [] },
  // 由工作台或独立入口显式传入；未传时按环境变量 / URL / localStorage 判定
  mock: { type: null, default: null },
  // 工作台通过路由 ?tab=ar|ap 下发的初始页签
  initialTab: { type: String, default: '' }
})

const basePermissions = computed(() =>
  (Array.isArray(props.permissions) ? props.permissions : []).filter(Boolean)
)

const mockEnabled = ref(
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled(Boolean(props.token))
)

const personaKey = ref(
  basePermissions.value.some(item => item.startsWith('fin:'))
    ? personaByPermissions(basePermissions.value).key
    : (mockEnabled.value ? 'chief' : '')
)

const effectivePermissions = computed(() => {
  if (mockEnabled.value && personaKey.value) {
    return findPersona(personaKey.value).permissions
  }
  return basePermissions.value
})

const permissionSet = computed(() => createPermissionSet(effectivePermissions.value))
const viewMode = computed(() => resolveViewMode(effectivePermissions.value))
const activeUserName = computed(() => props.userName || (mockEnabled.value ? '林清' : '当前用户'))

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

function canTab(tab) {
  return !tab?.permission || permissionSet.value.has(tab.permission)
}

function resolveInitialTab() {
  const requested = props.initialTab || readParam('tab')
  const matched = TABS.find(item => item.key === requested)
  if (matched && canTab(matched)) {
    return matched.key
  }
  const fallback = TABS.find(item => canTab(item))
  return fallback?.key || 'accounts'
}

const activeTab = ref(resolveInitialTab())
const arKey = ref(0)
const apKey = ref(0)
const budgetKey = ref(0)
const taxKey = ref(0)
const travelKey = ref(0)
const treasuryKey = ref(0)
const consolidationKey = ref(0)
const arSection = props.initialTab === 'ar' ? '' : readParam('asec')
const apSection = props.initialTab === 'ap' ? '' : readParam('psec')
const budgetSection = props.initialTab === 'budget' ? '' : readParam('bsec')
const taxSection = props.initialTab === 'tax' ? '' : readParam('tsec')
const travelSection = props.initialTab === 'travel' ? '' : readParam('tvsec')
const treasurySection = props.initialTab === 'treasury' ? '' : readParam('tysec')
const consolidationSection = props.initialTab === 'consolidation' ? '' : readParam('cnsec')

const client = computed(() =>
  createApi({
    token: props.token,
    apiBase: props.apiBase,
    tenantId: props.tenantId,
    userName: activeUserName.value,
    mock: mockEnabled.value
  })
)

const meta = reactive({ periods: [], accounts: [], categories: [], directions: [], auxiliaryTypes: [] })
const period = ref('')
const toast = ref('')
let toastTimer = null

const accounts = reactive({
  roots: [],
  items: [],
  totals: null,
  loading: false,
  error: '',
  filters: { keyword: '', category: 'ALL', direction: 'ALL', auxiliary: 'ALL' }
})

const vouchers = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  filters: { period: '', status: 'ALL', keyword: '' }
})

const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')
const selectedVoucherId = ref('')

const periods = reactive({ items: [], loading: false, error: '', selectedId: '', trial: null, trialLoading: false })

const editor = reactive({ open: false, mode: 'create', voucher: null, saving: false, error: '' })

const tabs = computed(() => TABS.map(tab => ({ ...tab, locked: !canTab(tab) })))
const isPartyTab = computed(() =>
  ['ar', 'ap', 'budget', 'tax', 'travel', 'treasury', 'consolidation'].includes(activeTab.value))
const headerTitle = computed(() => {
  if (activeTab.value === 'ar') return '应收与收入'
  if (activeTab.value === 'ap') return '应付与结算'
  if (activeTab.value === 'budget') return '全面预算'
  if (activeTab.value === 'tax') return '税务与发票'
  if (activeTab.value === 'travel') return '商旅与差旅'
  if (activeTab.value === 'treasury') return '资金与银企'
  if (activeTab.value === 'consolidation') return '集团合并'
  return '财务会计'
})
const headerSubtitle = computed(() => {
  if (activeTab.value === 'ar') {
    return '客户主数据 · 销售发票 · 收款核销 · 账龄分析 · 催收提醒'
  }
  if (activeTab.value === 'ap') {
    return '供应商主数据 · 采购发票 · 付款核销 · 账龄分析 · 预付款'
  }
  if (activeTab.value === 'budget') {
    return '预算模型 · 版本编制 · 提交审批锁定 · 执行数 · 差异分析与预算检查'
  }
  if (activeTab.value === 'tax') {
    return '税率税码 · 发票池 · 查验登记 · 增值税与附加税 · 企业所得税 · 税款缴纳 · 税务台账'
  }
  if (activeTab.value === 'travel') {
    return '出差申请与审批 · 差旅标准对照 · 机票酒店用车预订 · 改签取消 · 月度对账与回写报销'
  }
  if (activeTab.value === 'treasury') {
    return '银行账户 · 资金计划 · 收付款指令与执行 · 头寸与余额 · 票据管理 · 资金归集'
  }
  if (activeTab.value === 'consolidation') {
    return '合并架构与持股 · 内部交易对账 · 抵消分录 · 合并三表 · 多口径披露'
  }
  return '会计科目 · 凭证处理 · 期间关账 · 法定报表'
})

const viewLabel = computed(() => {
  if (viewMode.value === 'denied') {
    return ''
  }
  const persona = findPersona(personaKey.value)
  return mockEnabled.value ? `${persona.label}视图` : ''
})

const periodOptions = computed(() => meta.periods)

const detailPeriodName = computed(() =>
  meta.periods.find(item => item.id === detail.value?.period)?.name || ''
)

const voucherPeriodStatus = computed(() =>
  meta.periods.find(item => item.id === detail.value?.period)?.status || 'OPEN'
)

const voucherActions = computed(() =>
  voucherActionState(detail.value, {
    can: permission,
    userName: activeUserName.value,
    periodStatus: voucherPeriodStatus.value
  })
)

const closeStates = computed(() => {
  const result = {}
  periods.items.forEach(item => {
    result[item.id] = periodCloseState(item, {
      can: permission,
      trial: {
        balanced: item.balanced !== false,
        pendingCount: (item.pendingCount || 0) + (item.draftCount || 0)
      }
    })
  })
  return result
})

const reportFetchers = computed(() => ({
  balanceSheet: value => client.value.balanceSheet(value),
  profitLoss: value => client.value.profitLoss(value),
  cashFlow: value => client.value.cashFlow(value),
  ledger: params => client.value.ledger(params),
  journal: params => client.value.journal(params)
}))

const metaAccounts = computed(() =>
  (meta.accounts || []).map(item => ({
    ...item,
    id: item.id || `acc_${item.code}`
  }))
)

function permission(permissionName) {
  return permissionSet.value.has(permissionName)
}

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

async function loadMeta() {
  try {
    const data = await client.value.metaOptions({ period: period.value })
    meta.periods = data?.periods || []
    meta.accounts = data?.accounts || []
    meta.categories = data?.categories || []
    meta.directions = data?.directions || []
    meta.auxiliaryTypes = data?.auxiliaryTypes || []
    if (!period.value) {
      // 优先当前自然月，其次最近一个开放期间，避免默认落到年初空期间
      const current = currentPeriod()
      const matched = meta.periods.find(item => (item.periodNo || item.name) === current)
      const latestOpen = [...meta.periods].reverse().find(item => item.status === 'OPEN')
      period.value = matched?.id || latestOpen?.id || meta.periods[meta.periods.length - 1]?.id || ''
    }
    if (!vouchers.filters.period) {
      vouchers.filters.period = period.value
    }
    if (!periods.selectedId) {
      periods.selectedId = period.value
    }
  } catch {
    // 元数据失败不阻塞主流程，界面使用内置枚举
  }
}

async function loadAccounts() {
  accounts.loading = true
  accounts.error = ''
  try {
    const data = await client.value.accountsTree({
      period: period.value,
      ...accounts.filters
    })
    accounts.roots = data?.roots || []
    accounts.items = data?.items || []
    accounts.totals = data?.totals || null
  } catch (e) {
    accounts.roots = []
    accounts.items = []
    accounts.totals = null
    accounts.error = e.message || '科目表加载失败'
  } finally {
    accounts.loading = false
  }
}

async function loadVouchers(page = vouchers.page) {
  vouchers.loading = true
  vouchers.error = ''
  try {
    const data = await client.value.vouchers({
      period: vouchers.filters.period,
      status: vouchers.filters.status,
      keyword: vouchers.filters.keyword,
      page,
      size: vouchers.size
    })
    vouchers.items = data?.items || []
    vouchers.total = data?.total || 0
    vouchers.page = data?.page || page
  } catch (e) {
    vouchers.error = e.message || '凭证列表加载失败'
  } finally {
    vouchers.loading = false
  }
}

async function loadDetail(id) {
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await client.value.voucher(id)
  } catch (e) {
    detail.value = null
    detailError.value = e.message || '凭证加载失败'
  } finally {
    detailLoading.value = false
  }
}

async function loadPeriods() {
  periods.loading = true
  periods.error = ''
  try {
    const data = await client.value.periods()
    periods.items = data?.items || []
    if (!periods.selectedId) {
      periods.selectedId = period.value || periods.items[0]?.id || ''
    }
    await loadTrial(periods.selectedId || period.value)
  } catch (e) {
    periods.error = e.message || '期间数据加载失败'
  } finally {
    periods.loading = false
  }
}

async function loadTrial(periodId) {
  if (!periodId) {
    periods.trial = null
    return
  }
  periods.trialLoading = true
  try {
    periods.trial = await client.value.ledger({ period: periodId })
  } catch {
    periods.trial = null
  } finally {
    periods.trialLoading = false
  }
}

function refreshAll() {
  loadMeta()
  loadAccounts()
  if (activeTab.value === 'vouchers') {
    loadVouchers(1)
  }
  if (activeTab.value === 'periods') {
    loadPeriods()
  }
  if (activeTab.value === 'ar') {
    arKey.value += 1
  }
  if (activeTab.value === 'ap') {
    apKey.value += 1
  }
  if (activeTab.value === 'budget') {
    budgetKey.value += 1
  }
  if (activeTab.value === 'tax') {
    taxKey.value += 1
  }
  if (activeTab.value === 'travel') {
    travelKey.value += 1
  }
  if (activeTab.value === 'treasury') {
    treasuryKey.value += 1
  }
  if (activeTab.value === 'consolidation') {
    consolidationKey.value += 1
  }
}

function switchTab(key) {
  const tab = TABS.find(item => item.key === key)
  if (tab && !canTab(tab)) {
    const reason = TAB_PERMISSION_LABELS[tab.permission] || tab.permission
    showToast(`无法打开「${tab.label}」：当前账号缺少 ${tab.permission} 权限（${reason}）`)
    return
  }
  activeTab.value = key
  selectedVoucherId.value = ''
  detail.value = null
  if (key === 'vouchers') {
    loadVouchers(1)
  }
  if (key === 'periods') {
    loadPeriods()
  }
  if (key === 'accounts') {
    loadAccounts()
  }
  if (key === 'ar') {
    arKey.value += 1
  }
  if (key === 'ap') {
    apKey.value += 1
  }
  if (key === 'budget') {
    budgetKey.value += 1
  }
  if (key === 'tax') {
    taxKey.value += 1
  }
  if (key === 'travel') {
    travelKey.value += 1
  }
  if (key === 'treasury') {
    treasuryKey.value += 1
  }
  if (key === 'consolidation') {
    consolidationKey.value += 1
  }
}

function openTab(tab) {
  switchTab(tab.key)
}

watch(() => props.initialTab, value => {
  if (value && TABS.some(item => item.key === value)) {
    switchTab(value)
  }
})

function searchAccounts(filters) {
  accounts.filters = { ...filters }
  loadAccounts()
}

function resetAccounts() {
  accounts.filters = { keyword: '', category: 'ALL', direction: 'ALL', auxiliary: 'ALL' }
  loadAccounts()
}

async function saveAccount(id, payload) {
  if (id) {
    return client.value.updateAccount(id, payload)
  }
  return client.value.createAccount(payload)
}

function onAccountSaved(event) {
  showToast(event?.mode === 'edit' ? '会计科目已更新' : '会计科目已新增')
  loadAccounts()
}

function searchVouchers(filters) {
  vouchers.filters = { ...filters }
  loadVouchers(1)
}

function resetVouchers() {
  vouchers.filters = { period: period.value, status: 'ALL', keyword: '' }
  loadVouchers(1)
}

async function openVoucher(id) {
  selectedVoucherId.value = id
  await loadDetail(id)
}

function backToVouchers() {
  selectedVoucherId.value = ''
  detail.value = null
  loadVouchers(vouchers.page)
}

function openEditor(mode, voucher = null) {
  editor.mode = mode
  editor.voucher = voucher
  editor.error = ''
  editor.open = true
}

async function handleEditorSave({ payload, submit }) {
  editor.saving = true
  editor.error = ''
  try {
    let saved
    if (editor.mode === 'edit' && payload.id) {
      saved = await client.value.updateVoucher(payload.id, payload)
    } else {
      saved = await client.value.createVoucher(payload)
    }
    if (submit && saved?.id) {
      await client.value.submitVoucher(saved.id)
    }
    editor.open = false
    showToast(submit ? `凭证 ${saved?.no || ''} 已提交审核` : `凭证 ${saved?.no || ''} 已保存为草稿`)
    if (selectedVoucherId.value === saved?.id) {
      await loadDetail(saved.id)
    }
    loadVouchers(vouchers.page)
    loadPeriods()
  } catch (e) {
    editor.error = e.message || '凭证保存失败'
  } finally {
    editor.saving = false
  }
}

async function runVoucherAction(action) {
  const id = detail.value?.id
  if (!id) {
    return
  }
  const state = voucherActions.value[action]
  if (!state?.allowed) {
    return
  }
  try {
    if (action === 'submit') {
      await client.value.submitVoucher(id)
    } else if (action === 'review') {
      await client.value.reviewVoucher(id)
    } else if (action === 'post') {
      await client.value.postVoucher(id)
    } else if (action === 'reverse') {
      await client.value.reverseVoucher(id)
    }
    const labels = { submit: '已提交审核', review: '审核通过', post: '已记账', reverse: '已生成红冲凭证' }
    showToast(labels[action] || '操作成功')
    await loadDetail(id)
    loadVouchers(vouchers.page)
    loadPeriods()
  } catch (e) {
    showToast(e.message || '凭证操作失败')
  }
}

async function closePeriod(id) {
  try {
    await client.value.closePeriod(id)
    showToast('本期已关账')
    await loadPeriods()
    loadAccounts()
  } catch (e) {
    showToast(e.message || '关账失败')
  }
}

async function reopenPeriod(id) {
  try {
    await client.value.reopenPeriod(id)
    showToast('本期已反关账')
    await loadPeriods()
    loadAccounts()
  } catch (e) {
    showToast(e.message || '反关账失败')
  }
}

function selectPeriod(id) {
  periods.selectedId = id
  loadTrial(id)
}

function changePeriod(value) {
  period.value = value
  vouchers.filters.period = value
  if (activeTab.value === 'accounts') {
    loadAccounts()
  }
  loadMeta()
}

function changePersona(key) {
  personaKey.value = key
  const persona = findPersona(key)
  accounts.filters = { keyword: '', category: 'ALL', direction: 'ALL', auxiliary: 'ALL' }
  vouchers.filters = { period: period.value, status: 'ALL', keyword: '' }
  selectedVoucherId.value = ''
  detail.value = null
  const current = TABS.find(item => item.key === activeTab.value)
  if (current && !canTab(current)) {
    activeTab.value = TABS.find(item => canTab(item))?.key || 'accounts'
  }
  if (key === 'readonly') {
    activeTab.value = TABS.find(item => canTab(item))?.key || 'accounts'
  }
  if (activeTab.value === 'vouchers') {
    loadVouchers(1)
  }
  if (activeTab.value === 'accounts') {
    loadAccounts()
  }
  if (activeTab.value === 'ar') {
    arKey.value += 1
  }
  if (activeTab.value === 'ap') {
    apKey.value += 1
  }
  if (activeTab.value === 'budget') {
    budgetKey.value += 1
  }
  if (activeTab.value === 'tax') {
    taxKey.value += 1
  }
  if (activeTab.value === 'travel') {
    travelKey.value += 1
  }
  if (activeTab.value === 'treasury') {
    treasuryKey.value += 1
  }
  if (activeTab.value === 'consolidation') {
    consolidationKey.value += 1
  }
  showToast(`已切换到「${persona.label}」视角（演示）`)
}

function resetState() {
  accounts.roots = []
  accounts.items = []
  accounts.totals = null
  accounts.error = ''
  vouchers.items = []
  vouchers.total = 0
  vouchers.page = 1
  vouchers.error = ''
  periods.items = []
  periods.error = ''
  periods.trial = null
  detail.value = null
  detailError.value = ''
  selectedVoucherId.value = ''
}

function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  resetState()
  loadMeta()
  loadAccounts()
  if (activeTab.value === 'vouchers') {
    loadVouchers(1)
  }
  if (activeTab.value === 'periods') {
    loadPeriods()
  }
  if (activeTab.value === 'ar') {
    arKey.value += 1
  }
  if (activeTab.value === 'ap') {
    apKey.value += 1
  }
  if (activeTab.value === 'budget') {
    budgetKey.value += 1
  }
  if (activeTab.value === 'tax') {
    taxKey.value += 1
  }
  if (activeTab.value === 'travel') {
    travelKey.value += 1
  }
  if (activeTab.value === 'treasury') {
    treasuryKey.value += 1
  }
  if (activeTab.value === 'consolidation') {
    consolidationKey.value += 1
  }
  showToast(mockEnabled.value ? '已切换到演示数据' : '已切换到真实接口 /api/fin/**，请确认网关已就绪')
}

function openVoucherFromTax(entry) {
  const target = entry?.voucherNo || ''
  activeTab.value = 'vouchers'
  selectedVoucherId.value = ''
  detail.value = null
  vouchers.filters = { period: entry?.period || period.value, status: 'ALL', keyword: '' }
  loadVouchers(1)
  showToast(target ? `凭证 ${target} 已记账，已跳转至凭证列表` : '已跳转至凭证列表')
}

onMounted(async () => {
  await loadMeta()
  loadAccounts()
})

onBeforeUnmount(() => {
  clearTimeout(toastTimer)
})
</script>

<template>
  <div class="fin-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'chief'"
      :view-label="viewLabel"
      :title="headerTitle"
      :subtitle="headerSubtitle"
      :show-persona="mockEnabled && viewMode !== 'denied'"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
    />

    <div v-if="viewMode === 'denied'" class="fin-card fin-denied">
      <h3>无财务会计访问权限</h3>
      <p class="fin-muted">
        当前账号缺少 <code>fin:read</code> 权限，无法查看会计科目与凭证。请联系租户管理员在角色中授予财务会计权限。
      </p>
      <button class="fin-btn" type="button" @click="refreshAll">重新检查权限</button>
    </div>

    <template v-else>
      <div class="fin-tabbar">
        <nav class="fin-tabs" aria-label="财务会计导航">
          <button
            v-for="tab in tabs"
            :key="tab.key"
            class="fin-tab"
            :class="{ active: activeTab === tab.key, 'is-locked': tab.locked }"
            type="button"
            :aria-disabled="tab.locked"
            :title="tab.locked ? `缺少 ${tab.permission} 权限，无法打开${tab.label}` : tab.label"
            @click="openTab(tab)"
          >
            {{ tab.label }}
            <span v-if="tab.locked" class="fin-tab-lock">无权限</span>
          </button>
        </nav>
        <div class="fin-tabbar-right">
          <label v-if="!isPartyTab" class="fin-period-switch">
            <span>会计期间</span>
            <select :value="period" aria-label="切换会计期间" @change="changePeriod($event.target.value)">
              <option v-for="item in periodOptions" :key="item.id" :value="item.id">
                {{ item.name || item.id }}{{ item.status === 'CLOSED' ? '（已关账）' : '' }}
              </option>
            </select>
          </label>
          <button class="fin-btn small" type="button" @click="refreshAll">刷新</button>
        </div>
      </div>

      <main class="fin-content">
        <AccountsView
          v-if="activeTab === 'accounts'"
          :tree="accounts.roots"
          :items="accounts.items"
          :totals="accounts.totals"
          :loading="accounts.loading"
          :error="accounts.error"
          :period="period"
          :filters="accounts.filters"
          :can-write="permission(FIN_PERMISSIONS.ACCOUNT_WRITE)"
          :save-account="saveAccount"
          :categories="meta.categories"
          :directions="meta.directions"
          :auxiliary-types="meta.auxiliaryTypes"
          @search="searchAccounts"
          @reset="resetAccounts"
          @retry="loadAccounts"
          @saved="onAccountSaved"
        />

        <VouchersView
          v-else-if="activeTab === 'vouchers' && !selectedVoucherId"
          :items="vouchers.items"
          :total="vouchers.total"
          :page="vouchers.page"
          :size="vouchers.size"
          :loading="vouchers.loading"
          :error="vouchers.error"
          :filters="vouchers.filters"
          :periods="meta.periods"
          :can-write="permission(FIN_PERMISSIONS.VOUCHER_WRITE)"
          @search="searchVouchers"
          @reset="resetVouchers"
          @page-change="loadVouchers"
          @create="openEditor('create')"
          @view="openVoucher"
        />

        <VoucherDetail
          v-else-if="activeTab === 'vouchers'"
          :voucher="detail"
          :loading="detailLoading"
          :error="detailError"
          :actions="voucherActions"
          :period-name="detailPeriodName"
          @back="backToVouchers"
          @retry="loadDetail(selectedVoucherId)"
          @action="runVoucherAction"
          @edit="openEditor('edit', detail)"
        />

        <ArView
          v-else-if="activeTab === 'ar'"
          :key="`ar-${arKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :initial-section="arSection"
        />

        <ApView
          v-else-if="activeTab === 'ap'"
          :key="`ap-${apKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :initial-section="apSection"
        />

        <BudgetView
          v-else-if="activeTab === 'budget'"
          :key="`budget-${budgetKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :user-name="activeUserName"
          :initial-section="budgetSection"
        />

        <TaxView
          v-else-if="activeTab === 'tax'"
          :key="`tax-${taxKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :initial-section="taxSection"
          @open-voucher="openVoucherFromTax"
        />

        <TravelView
          v-else-if="activeTab === 'travel'"
          :key="`travel-${travelKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :user-name="activeUserName"
          :initial-section="travelSection"
        />

        <TreasuryView
          v-else-if="activeTab === 'treasury'"
          :key="`treasury-${treasuryKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :user-name="activeUserName"
          :initial-section="treasurySection"
        />

        <ConsolidationView
          v-else-if="activeTab === 'consolidation'"
          :key="`consolidation-${consolidationKey}`"
          :client="client"
          :permissions="effectivePermissions"
          :user-name="activeUserName"
          :initial-section="consolidationSection"
        />

        <PeriodsView
          v-else-if="activeTab === 'periods'"
          :periods="periods.items"
          :selected-period="periods.selectedId"
          :trial="periods.trial"
          :close-states="closeStates"
          :loading="periods.loading"
          :error="periods.error"
          :can-close="permission(FIN_PERMISSIONS.PERIOD_CLOSE)"
          @select="selectPeriod"
          @close="closePeriod"
          @reopen="reopenPeriod"
          @retry="loadPeriods"
        />

        <ReportsView
          v-else-if="activeTab === 'reports'"
          :periods="meta.periods"
          :accounts="metaAccounts"
          :default-period="period"
          :fetchers="reportFetchers"
          :can-read="permission(FIN_PERMISSIONS.REPORT_READ)"
        />
      </main>
    </template>

    <VoucherEditor
      v-if="editor.open"
      :mode="editor.mode"
      :voucher="editor.voucher"
      :accounts="metaAccounts"
      :periods="meta.periods"
      :saving="editor.saving"
      :error="editor.error"
      :default-period="period"
      @close="editor.open = false"
      @save="handleEditorSave"
    />

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
