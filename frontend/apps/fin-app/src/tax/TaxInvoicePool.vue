<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { taxInvoiceActionState } from './actions'
import {
  TAX_INVOICE_STATUSES,
  TAX_INVOICE_TYPES,
  rateText,
  taxInvoiceDirectionMeta,
  taxInvoiceStatusMeta,
  taxInvoiceTypeLabel
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canFile: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const direction = ref('OUTPUT')
const filters = ref({ keyword: '', status: 'ALL', period: '' })
const periods = ref([])
const rates = ref([])
const busyId = ref('')
const modal = ref({ open: false, saving: false, error: '' })
const form = ref({
  direction: 'OUTPUT',
  type: 'VAT_SPECIAL',
  code: '',
  no: '',
  invoiceDate: '2026-12-18',
  counterparty: '',
  taxNo: '',
  amount: 100000,
  taxRate: 0.13,
  memo: ''
})
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)
const directionTabs = [
  { key: 'OUTPUT', label: '销项发票' },
  { key: 'INPUT', label: '进项发票' },
  { key: 'ALL', label: '全部发票' }
]

function can(permission) {
  return permission === 'fin:tax:file' ? props.canFile : false
}

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.taxInvoices({
      direction: direction.value,
      status: filters.value.status,
      keyword: filters.value.keyword,
      period: filters.value.period
    })
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '发票池加载失败' }
  }
}

async function loadMeta() {
  try {
    const [periodData, rateData] = await Promise.all([
      props.client.taxPeriods(),
      props.client.taxRates({ status: 'ACTIVE' })
    ])
    periods.value = periodData?.items || []
    rates.value = (rateData?.items || []).filter(item => item.status === 'ACTIVE')
    if (!form.value.taxRate && rates.value.length) {
      form.value.taxRate = rates.value[0].rate
    }
  } catch {
    periods.value = []
    rates.value = []
  }
}

function switchDirection(key) {
  direction.value = key
  load()
}

function search() {
  filters.value.keyword = filters.value.keyword.trim()
  load()
}

function reset() {
  filters.value = { keyword: '', status: 'ALL', period: '' }
  load()
}

function openVerify() {
  if (!props.canFile) {
    showToast('缺少 fin:tax:file 权限，无法查验登记发票')
    return
  }
  form.value = {
    direction: direction.value === 'ALL' ? 'OUTPUT' : direction.value,
    type: 'VAT_SPECIAL',
    code: '',
    no: '',
    invoiceDate: '2026-12-18',
    counterparty: '',
    taxNo: '',
    amount: 100000,
    taxRate: rates.value[0]?.rate ?? 0.13,
    memo: ''
  }
  modal.value = { open: true, saving: false, error: '' }
}

async function submitVerify() {
  modal.value = { ...modal.value, saving: true, error: '' }
  try {
    if (!/^\d{12}$/.test(form.value.code.trim())) {
      throw new Error('发票代码必须为 12 位数字')
    }
    if (!/^\d{8,20}$/.test(form.value.no.trim())) {
      throw new Error('发票号码必须为 8-20 位数字')
    }
    await props.client.verifyTaxInvoice({
      ...form.value,
      taxRate: Number(form.value.taxRate) || 0,
      amount: Number(form.value.amount) || 0
    })
    modal.value = { open: false, saving: false, error: '' }
    showToast('发票查验一致，已登记至发票池')
    await load()
    emit('changed', '')
  } catch (e) {
    modal.value = { ...modal.value, saving: false, error: e.message || '发票查验失败' }
  }
}

async function recheck(item) {
  const state = taxInvoiceActionState(item, { can }).verify
  if (!state.allowed) {
    showToast(state.reason)
    return
  }
  busyId.value = item.id
  try {
    await props.client.recheckTaxInvoice(item.id)
    showToast(`发票 ${item.no} 查验通过`)
    await load()
    emit('changed', '')
  } catch (e) {
    showToast(e.message || '发票查验失败')
  } finally {
    busyId.value = ''
  }
}

async function register(item) {
  const state = taxInvoiceActionState(item, { can }).register
  if (!state.allowed) {
    showToast(state.reason)
    return
  }
  busyId.value = item.id
  try {
    await props.client.registerTaxInvoice(item.id)
    showToast(`发票 ${item.no} 已登记入账`)
    await load()
    emit('changed', '')
  } catch (e) {
    showToast(e.message || '发票登记失败')
  } finally {
    busyId.value = ''
  }
}

onMounted(() => {
  load()
  loadMeta()
})
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-view-switch" role="tablist" aria-label="发票方向">
        <button
          v-for="item in directionTabs"
          :key="item.key"
          class="fin-btn small"
          :class="{ 'is-on': direction === item.key }"
          type="button"
          @click="switchDirection(item.key)"
        >
          {{ item.label }}
        </button>
      </div>
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="发票代码 / 号码 / 往来单位" aria-label="搜索发票" @keyup.enter="search" />
        </label>
        <label class="fin-field">
          <span>发票状态</span>
          <select v-model="filters.status" aria-label="按发票状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in TAX_INVOICE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>所属期</span>
          <select v-model="filters.period" aria-label="按所属期筛选">
            <option value="">全部期间</option>
            <option v-for="item in periods" :key="item.id" :value="item.id">{{ item.name || item.id }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          共 <b>{{ list.total }}</b> 张 · 含税合计 <b>{{ money(list.summary.amount) }}</b> · 税额 <b>{{ money(list.summary.taxAmount) }}</b> · 待查验 <b>{{ list.summary.pending || 0 }}</b> · 异常 <b class="fin-danger-text">{{ list.summary.abnormal || 0 }}</b>
        </div>
        <button class="fin-btn primary" type="button" :disabled="!canFile" :title="canFile ? '' : '缺少 fin:tax:file 权限'" @click="openVerify">
          查验登记
        </button>
      </div>
      <p v-if="!canFile" class="fin-perm-hint">发票查验登记与入账已禁用：缺少 <code>fin:tax:file</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载发票池…" />
      <StatusState v-else-if="list.error" state="error" title="发票池加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="没有符合条件的发票"
        description="调整筛选条件，或登记一张新发票。"
      >
        <template #action>
          <button class="fin-btn" type="button" :disabled="!canFile" @click="openVerify">查验登记</button>
        </template>
      </StatusState>

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>发票代码 / 号码</th>
              <th>方向 / 类型</th>
              <th>往来单位</th>
              <th>开票 / 所属期</th>
              <th class="right">不含税</th>
              <th class="right">税率</th>
              <th class="right">税额</th>
              <th class="right">含税</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.code }}</span>
              </td>
              <td>
                <StatusBadge :label="taxInvoiceDirectionMeta(item.direction).label" :tone="taxInvoiceDirectionMeta(item.direction).tone" />
                <span class="fin-cell-sub fin-muted">{{ taxInvoiceTypeLabel(item.type) }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.counterparty }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.taxNo }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.invoiceDate }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.period }}</span>
              </td>
              <td class="right fin-num">{{ money(item.amount) }}</td>
              <td class="right fin-num">{{ rateText(item.taxRate) }}</td>
              <td class="right fin-num">{{ money(item.taxAmount) }}</td>
              <td class="right fin-num">{{ money(item.total) }}</td>
              <td>
                <StatusBadge :label="taxInvoiceStatusMeta(item.status).label" :tone="taxInvoiceStatusMeta(item.status).tone" />
                <span v-if="item.abnormalReason" class="fin-cell-sub fin-danger-text">{{ item.abnormalReason }}</span>
                <span v-else-if="item.voucherNo" class="fin-cell-sub fin-muted">{{ item.voucherNo }}</span>
              </td>
              <td class="right">
                <div class="fin-row-actions">
                  <button
                    v-if="taxInvoiceActionState(item, { can }).verify.visible"
                    class="fin-btn small"
                    type="button"
                    :disabled="busyId === item.id || !taxInvoiceActionState(item, { can }).verify.allowed"
                    :title="taxInvoiceActionState(item, { can }).verify.reason"
                    @click="recheck(item)"
                  >
                    查验
                  </button>
                  <button
                    v-if="taxInvoiceActionState(item, { can }).register.visible"
                    class="fin-btn small"
                    type="button"
                    :disabled="busyId === item.id || !taxInvoiceActionState(item, { can }).register.allowed"
                    :title="taxInvoiceActionState(item, { can }).register.reason"
                    @click="register(item)"
                  >
                    入账
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="modal.open" class="fin-mask" role="presentation">
      <div class="fin-modal fin-modal-wide" role="dialog" aria-modal="true" aria-label="发票查验登记">
        <div class="fin-modal-head">
          <div>
            <h3>发票查验登记</h3>
            <p class="fin-modal-sub fin-muted">录入发票要素后与税务底账查验比对，查验一致后进入发票池。</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="modal.open = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field">
              <span>发票方向</span>
              <select v-model="form.direction">
                <option value="OUTPUT">销项发票</option>
                <option value="INPUT">进项发票</option>
              </select>
            </label>
            <label class="fin-field">
              <span>发票类型</span>
              <select v-model="form.type">
                <option v-for="item in TAX_INVOICE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>发票代码</span>
              <input v-model="form.code" type="text" maxlength="12" placeholder="12 位数字" />
            </label>
            <label class="fin-field">
              <span>发票号码</span>
              <input v-model="form.no" type="text" maxlength="20" placeholder="8-20 位数字" />
            </label>
            <label class="fin-field">
              <span>开票日期</span>
              <input v-model="form.invoiceDate" type="date" />
            </label>
            <label class="fin-field">
              <span>往来单位</span>
              <input v-model="form.counterparty" type="text" placeholder="客户或供应商名称" />
            </label>
            <label class="fin-field">
              <span>纳税人识别号</span>
              <input v-model="form.taxNo" type="text" placeholder="统一社会信用代码" />
            </label>
            <label class="fin-field">
              <span>不含税金额</span>
              <input v-model.number="form.amount" type="number" min="0" step="0.01" />
            </label>
            <label class="fin-field">
              <span>税率</span>
              <select v-model.number="form.taxRate">
                <option v-for="item in rates" :key="item.id" :value="item.rate">{{ item.name }}（{{ rateText(item.rate) }}）</option>
              </select>
            </label>
            <label class="fin-field">
              <span>税额</span>
              <input :value="money(Number(form.amount) * Number(form.taxRate))" type="text" disabled />
            </label>
            <label class="fin-field fin-field-wide">
              <span>备注</span>
              <input v-model="form.memo" type="text" placeholder="业务摘要" />
            </label>
          </div>
          <p v-if="modal.error" class="fin-form-error">{{ modal.error }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="modal.open = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="modal.saving" @click="submitVerify">
            {{ modal.saving ? '查验中…' : '查验并登记' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
