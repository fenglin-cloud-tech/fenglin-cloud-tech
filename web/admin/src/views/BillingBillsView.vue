<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { api } from '../api'
import { session } from '../store'
import AdminShell from '../components/AdminShell.vue'
import StatusPill from '../components/StatusPill.vue'
import TenantBar from '../components/TenantBar.vue'
import { useTenantSelection } from '../billing/useTenantSelection'
import { BILL_STATUSES, PAYMENT_METHODS, INVOICE_TYPES, statusLabel } from '../billing/labels'
import { formatDate, formatDateTime, formatMoney } from '../billing/format'

const INVOICE_TYPE_SHORT = {
  VAT_SPECIAL: '增值税专票',
  VAT_NORMAL: '增值税普票',
  ELECTRONIC: '电子发票'
}

const { tenantId, tenants, loading: tenantLoading, loadTenants } = useTenantSelection()

const bills = ref([])
const total = ref(0)
const page = ref(1)
const size = 20
const statusFilter = ref('')
const loading = ref(false)
const detailLoading = ref(false)
const selectedBill = ref(null)
const error = ref('')
const notice = ref('')
const saving = ref(false)

const paymentForm = reactive({
  amount: '',
  currency: 'CNY',
  method: 'BANK_TRANSFER',
  referenceNo: '',
  paidAt: new Date().toISOString().slice(0, 16),
  remark: '',
  attachmentRef: ''
})

const invoiceForm = reactive({
  invoiceType: 'VAT_SPECIAL',
  title: '',
  taxNo: '',
  amount: '',
  taxAmount: '',
  remark: ''
})

const invoiceDrafts = reactive({})
const issuingInvoice = ref(null)

const filteredBills = computed(() =>
  statusFilter.value
    ? bills.value.filter(bill => bill.status === statusFilter.value)
    : bills.value
)

const unpaidAmount = computed(() =>
  bills.value
    .filter(bill => ['ISSUED', 'PARTIALLY_PAID', 'OVERDUE'].includes(bill.status))
    .reduce((sum, bill) => sum + Number(bill.totalAmount) - Number(bill.paidAmount), 0)
)

const overdueCount = computed(() => bills.value.filter(bill => bill.status === 'OVERDUE').length)

const outstanding = computed(() => {
  if (!selectedBill.value) {
    return 0
  }
  return Math.max(0, Number(selectedBill.value.totalAmount) - Number(selectedBill.value.paidAmount))
})

const invoicedTotal = computed(() =>
  (selectedBill.value?.invoices || [])
    .filter(invoice => invoice.status !== 'VOID')
    .reduce((sum, invoice) => sum + Number(invoice.totalAmount), 0)
)

const invoiceable = computed(() =>
  Math.max(0, Number(selectedBill.value?.totalAmount || 0) - invoicedTotal.value)
)

function normalizeError(e) {
  const details = e.details ? `（${JSON.stringify(e.details)}）` : ''
  return `${e.code ? `[${e.code}] ` : ''}${e.message}${details}`
}

function paymentMethodLabel(value) {
  return PAYMENT_METHODS.find(method => method.value === value)?.label || value || '—'
}

async function loadBills() {
  if (!tenantId.value) {
    return
  }
  loading.value = true
  error.value = ''
  try {
    const data = await api.billingBills(session.token, tenantId.value, { page: page.value, size })
    bills.value = data?.items || data || []
    total.value = data?.total ?? bills.value.length
    if (selectedBill.value && !bills.value.some(bill => bill.billId === selectedBill.value.billId)) {
      selectedBill.value = null
    }
  } catch (e) {
    bills.value = []
    total.value = 0
    error.value = normalizeError(e)
  } finally {
    loading.value = false
  }
}

async function selectBill(billId) {
  detailLoading.value = true
  error.value = ''
  notice.value = ''
  try {
    selectedBill.value = await api.billingBill(session.token, billId)
    paymentForm.amount = outstanding.value ? outstanding.value.toFixed(2) : ''
    paymentForm.currency = selectedBill.value.currency || 'CNY'
    invoiceForm.amount = invoiceable.value ? invoiceable.value.toFixed(2) : ''
    invoiceForm.taxAmount = ''
    invoiceForm.title = tenants.value.find(item => item.tenantId === selectedBill.value.tenantId)?.tenantName || selectedBill.value.tenantId
    invoiceForm.taxNo = ''
    const invoices = selectedBill.value.invoices || []
    invoices.forEach(invoice => {
      if (!invoiceDrafts[invoice.invoiceId]) {
        invoiceDrafts[invoice.invoiceId] = {
          invoiceNo: '',
          issuedAt: new Date().toISOString().slice(0, 16),
          fileRef: ''
        }
      }
    })
  } catch (e) {
    error.value = normalizeError(e)
    selectedBill.value = null
  } finally {
    detailLoading.value = false
  }
}

async function reloadDetail() {
  if (selectedBill.value) {
    await selectBill(selectedBill.value.billId)
  }
}

async function refreshAll() {
  await loadTenants()
  await loadBills()
  await reloadDetail()
}

async function issueBill(bill) {
  if (!window.confirm(`确认出具账单 ${bill.billNo}？出具后金额不可修改。`)) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    await api.issueBillingBill(session.token, bill.billId)
    notice.value = `账单 ${bill.billNo} 已出具`
    await refreshAll()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

async function voidBill(bill) {
  if (!window.confirm(`确认作废账单 ${bill.billNo}？仅未收款账单可作废。`)) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    await api.voidBillingBill(session.token, bill.billId)
    notice.value = `账单 ${bill.billNo} 已作废`
    await refreshAll()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

async function registerPayment() {
  if (!selectedBill.value) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const body = {
      amount: String(paymentForm.amount),
      currency: paymentForm.currency,
      method: paymentForm.method,
      referenceNo: paymentForm.referenceNo,
      paidAt: new Date(paymentForm.paidAt).toISOString(),
      remark: paymentForm.remark || undefined
    }
    if (paymentForm.attachmentRef) {
      body.attachmentRef = paymentForm.attachmentRef
    }
    const payment = await api.registerBillingPayment(session.token, selectedBill.value.billId, body)
    notice.value = `收款已登记，账单状态 ${payment.billStatus}`
    paymentForm.referenceNo = ''
    paymentForm.remark = ''
    paymentForm.attachmentRef = ''
    await refreshAll()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

async function applyInvoice() {
  if (!selectedBill.value) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const body = {
      invoiceType: invoiceForm.invoiceType,
      title: invoiceForm.title,
      taxNo: invoiceForm.taxNo,
      amount: String(invoiceForm.amount),
      taxAmount: String(invoiceForm.taxAmount || '0'),
      remark: invoiceForm.remark || undefined
    }
    const invoice = await api.applyBillingInvoice(session.token, selectedBill.value.billId, body)
    notice.value = `发票申请已登记（${invoice.invoiceId}），累计开票不超过账单未开票金额`
    invoiceForm.amount = ''
    invoiceForm.taxAmount = ''
    invoiceForm.remark = ''
    await refreshAll()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

function draftFor(invoice) {
  if (!invoiceDrafts[invoice.invoiceId]) {
    invoiceDrafts[invoice.invoiceId] = {
      invoiceNo: '',
      issuedAt: new Date().toISOString().slice(0, 16),
      fileRef: ''
    }
  }
  return invoiceDrafts[invoice.invoiceId]
}

function openIssueInvoice(invoice) {
  draftFor(invoice)
  issuingInvoice.value = invoice
}

async function issueInvoice(invoice) {
  const draft = draftFor(invoice)
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    await api.issueBillingInvoice(session.token, invoice.invoiceId, {
      invoiceNo: draft.invoiceNo,
      issuedAt: new Date(draft.issuedAt).toISOString(),
      fileRef: draft.fileRef || null
    })
    notice.value = '发票已开具，金额不可再修改'
    issuingInvoice.value = null
    await refreshAll()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

async function voidInvoice(invoice) {
  if (!window.confirm(`确认作废发票 ${invoice.invoiceNo || invoice.invoiceId}？作废后需重开。`)) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    await api.voidBillingInvoice(session.token, invoice.invoiceId, '管理端作废')
    notice.value = '发票已作废，请重新申请开具'
    await refreshAll()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

function changePage(next) {
  page.value = Math.max(1, next)
  loadBills()
}

watch(
  tenantId,
  value => {
    if (value) {
      page.value = 1
      selectedBill.value = null
      loadBills()
    }
  },
  { immediate: true }
)
</script>

<template>
  <AdminShell
    active="bills"
    title="账单与收款"
    subtitle="账期账单、账单行、线下收款登记与订阅发票；金额为 DECIMAL(20,4) 字符串，账单号 BILL-{yyyyMM}-{tenantCode}-{4 位序号}。"
  >
    <template #actions>
      <button class="btn" type="button" :disabled="loading" @click="refreshAll">
        {{ loading ? '加载中…' : '刷新账单' }}
      </button>
    </template>

    <TenantBar v-model="tenantId" :loading="tenantLoading || loading" @refresh="refreshAll" />

    <div v-if="error" class="alert danger">
      <span>{{ error }}</span>
      <button class="btn small" type="button" @click="error = ''">关闭</button>
    </div>
    <div v-if="notice" class="alert ok">{{ notice }}</div>

    <div class="stats billing-stats">
      <div class="stat">
        <span class="muted">账单总数</span>
        <div class="num">{{ total }}</div>
      </div>
      <div class="stat">
        <span class="muted">待收金额</span>
        <div class="num" style="font-size: 20px;">{{ formatMoney(unpaidAmount) }}</div>
      </div>
      <div class="stat">
        <span class="muted">逾期账单</span>
        <div class="num">{{ overdueCount }}</div>
      </div>
      <div class="stat">
        <span class="muted">当前筛选</span>
        <div class="num" style="font-size: 18px;">{{ statusFilter || '全部' }}</div>
      </div>
    </div>

    <section class="card">
      <div class="section-head-row">
        <h2>账单列表</h2>
        <div class="filter-chips">
          <button
            class="chip"
            :class="{ active: statusFilter === '' }"
            type="button"
            @click="statusFilter = ''"
          >
            全部
          </button>
          <button
            v-for="status in BILL_STATUSES"
            :key="status"
            class="chip"
            :class="{ active: statusFilter === status }"
            type="button"
            @click="statusFilter = status"
          >
            {{ statusLabel(status) }}
          </button>
        </div>
      </div>

      <table>
        <thead>
          <tr>
            <th>账单号</th>
            <th>账期</th>
            <th>总额</th>
            <th>已收</th>
            <th>状态</th>
            <th>到期日</th>
            <th>出具时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="bill in filteredBills" :key="bill.billId">
            <td>
              <button class="link-btn" type="button" @click="selectBill(bill.billId)">{{ bill.billNo }}</button>
              <div class="muted mono">{{ bill.billId }}</div>
            </td>
            <td>{{ formatDate(bill.periodStart) }} 至 {{ formatDate(bill.periodEnd) }}</td>
            <td>{{ formatMoney(bill.totalAmount, bill.currency) }}</td>
            <td>{{ formatMoney(bill.paidAmount, bill.currency) }}</td>
            <td><StatusPill :status="bill.status" /></td>
            <td>{{ bill.dueDate || '—' }}</td>
            <td>{{ bill.issuedAt ? formatDateTime(bill.issuedAt) : '—' }}</td>
            <td class="row-actions">
              <button class="btn small" type="button" @click="selectBill(bill.billId)">详情</button>
              <button
                v-if="bill.status === 'DRAFT'"
                class="btn small"
                type="button"
                :disabled="saving"
                @click="issueBill(bill)"
              >
                出具
              </button>
              <button
                v-if="['DRAFT', 'ISSUED', 'OVERDUE'].includes(bill.status) && Number(bill.paidAmount) === 0"
                class="btn small"
                type="button"
                :disabled="saving"
                @click="voidBill(bill)"
              >
                作废
              </button>
            </td>
          </tr>
          <tr v-if="!filteredBills.length && !loading">
            <td colspan="8" class="muted empty-cell">暂无账单</td>
          </tr>
        </tbody>
      </table>

      <div v-if="total > size" class="pager">
        <button class="btn small" type="button" :disabled="page <= 1" @click="changePage(page - 1)">上一页</button>
        <span class="muted">第 {{ page }} 页 / 共 {{ Math.ceil(total / size) }} 页</span>
        <button class="btn small" type="button" :disabled="page >= Math.ceil(total / size)" @click="changePage(page + 1)">下一页</button>
      </div>
    </section>

    <section v-if="selectedBill" class="card">
      <div class="section-head-row">
        <div>
          <h2>{{ selectedBill.billNo }}</h2>
          <p class="muted">
            {{ formatDate(selectedBill.periodStart) }} 至 {{ formatDate(selectedBill.periodEnd) }} ·
            到期 {{ selectedBill.dueDate }} · 创建人 {{ selectedBill.createdBy }}
          </p>
        </div>
        <StatusPill :status="selectedBill.status" />
      </div>

      <div v-if="detailLoading" class="muted">正在加载账单详情…</div>
      <template v-else>
        <div class="money-strip">
          <span>小计 <b>{{ formatMoney(selectedBill.subtotal, selectedBill.currency) }}</b></span>
          <span>折扣 <b>{{ formatMoney(selectedBill.discount, selectedBill.currency) }}</b></span>
          <span>税额（{{ Number(selectedBill.taxRate) * 100 }}%）<b>{{ formatMoney(selectedBill.taxAmount, selectedBill.currency) }}</b></span>
          <span>总额 <b>{{ formatMoney(selectedBill.totalAmount, selectedBill.currency) }}</b></span>
          <span>已收 <b>{{ formatMoney(selectedBill.paidAmount, selectedBill.currency) }}</b></span>
          <span>待收 <b>{{ formatMoney(outstanding, selectedBill.currency) }}</b></span>
        </div>
        <p v-if="selectedBill.usageIncomplete" class="alert warn">
          用量缺失或未启用，账单已标注 usageIncomplete；本期用量按 0 计价。
        </p>

        <h3>账单行</h3>
        <table class="compact">
          <thead>
            <tr><th>类型</th><th>项目</th><th>说明</th><th>数量</th><th>单价</th><th>金额</th><th>税</th></tr>
          </thead>
          <tbody>
            <tr v-for="line in selectedBill.lines || []" :key="line.lineId">
              <td>{{ line.lineType }}</td>
              <td class="mono">{{ line.itemCode }}</td>
              <td>{{ line.description }}</td>
              <td>{{ line.quantity }}</td>
              <td>{{ formatMoney(line.unitPrice, selectedBill.currency) }}</td>
              <td>{{ formatMoney(line.amount, selectedBill.currency) }}</td>
              <td>{{ formatMoney(line.taxAmount, selectedBill.currency) }}</td>
            </tr>
            <tr v-if="!(selectedBill.lines || []).length">
              <td colspan="7" class="muted empty-cell">暂无账单行</td>
            </tr>
          </tbody>
        </table>

        <div class="two-col" style="margin-top: 20px;">
          <div>
            <h3>收款记录</h3>
            <table class="compact">
              <thead><tr><th>回单号</th><th>金额</th><th>方式</th><th>收款时间</th><th>状态</th></tr></thead>
              <tbody>
                <tr v-for="payment in selectedBill.payments || []" :key="payment.paymentId">
                  <td class="mono">{{ payment.referenceNo }}</td>
                  <td>{{ formatMoney(payment.amount, payment.currency) }}</td>
                  <td>{{ paymentMethodLabel(payment.method) }}</td>
                  <td>{{ formatDateTime(payment.paidAt) }}</td>
                  <td><StatusPill :status="payment.status" /></td>
                </tr>
                <tr v-if="!(selectedBill.payments || []).length">
                  <td colspan="5" class="muted empty-cell">暂无收款</td>
                </tr>
              </tbody>
            </table>
            <p class="muted" style="font-size: 12px;">
              线下汇款登记后更新账单 paid_amount 与状态；重复回单号返回 409 FL120801。
            </p>
          </div>

          <div>
            <h3>登记收款</h3>
            <form class="stack-form" @submit.prevent="registerPayment">
              <label class="field">
                <span>收款金额（字符串）</span>
                <input v-model="paymentForm.amount" required />
              </label>
              <label class="field">
                <span>币种</span>
                <input v-model="paymentForm.currency" />
              </label>
              <label class="field">
                <span>收款方式</span>
                <select v-model="paymentForm.method">
                  <option v-for="method in PAYMENT_METHODS" :key="method.value" :value="method.value">
                    {{ method.label }}（{{ method.value }}）
                  </option>
                </select>
              </label>
              <label class="field">
                <span>银行流水 / 回单号（租户内唯一）</span>
                <input v-model="paymentForm.referenceNo" required placeholder="PAY-20261220-001" />
              </label>
              <label class="field">
                <span>收款时间</span>
                <input v-model="paymentForm.paidAt" type="datetime-local" required />
              </label>
              <label class="field">
                <span>备注</span>
                <input v-model="paymentForm.remark" />
              </label>
              <label class="field">
                <span>回单附件引用（可选）</span>
                <input v-model="paymentForm.attachmentRef" placeholder="附件 ID 或对象存储引用" />
              </label>
              <button class="btn primary" type="submit" :disabled="saving">登记收款</button>
            </form>
          </div>
        </div>

        <div class="section-head-row" style="margin-top: 26px;">
          <h3>订阅发票</h3>
          <span class="muted">累计开票 {{ formatMoney(invoicedTotal, selectedBill.currency) }} · 可开票 {{ formatMoney(invoiceable, selectedBill.currency) }}</span>
        </div>
        <div class="table-scroll">
          <table class="compact bill-invoices-table">
            <thead>
              <tr><th>发票号</th><th>类型</th><th>抬头</th><th>金额</th><th>税额</th><th>价税合计</th><th>状态</th><th>开具时间</th><th>操作</th></tr>
            </thead>
            <tbody>
              <tr v-for="invoice in selectedBill.invoices || []" :key="invoice.invoiceId">
                <td class="mono">{{ invoice.invoiceNo || '—' }}</td>
                <td>{{ INVOICE_TYPE_SHORT[invoice.invoiceType] || invoice.invoiceType }}</td>
                <td>{{ invoice.title }}<div class="muted mono">{{ invoice.taxNo }}</div></td>
                <td>{{ formatMoney(invoice.amount, selectedBill.currency) }}</td>
                <td>{{ formatMoney(invoice.taxAmount, selectedBill.currency) }}</td>
                <td>{{ formatMoney(invoice.totalAmount, selectedBill.currency) }}</td>
                <td><StatusPill kind="invoice" :status="invoice.status" /></td>
                <td>{{ invoice.issuedAt ? formatDateTime(invoice.issuedAt) : '—' }}</td>
                <td class="row-actions">
                  <button
                    v-if="invoice.status === 'APPLIED'"
                    class="btn small"
                    type="button"
                    :disabled="saving"
                    @click="openIssueInvoice(invoice)"
                  >
                    开具
                  </button>
                  <button
                    v-if="invoice.status !== 'VOID'"
                    class="btn small"
                    type="button"
                    :disabled="saving"
                    @click="voidInvoice(invoice)"
                  >
                    作废
                  </button>
                </td>
              </tr>
              <tr v-if="!(selectedBill.invoices || []).length">
                <td colspan="9" class="muted empty-cell">暂无发票，可在下方申请</td>
              </tr>
            </tbody>
          </table>
        </div>

        <form v-if="issuingInvoice" class="action-panel" @submit.prevent="issueInvoice(issuingInvoice)">
          <h3>开具发票 · {{ issuingInvoice.invoiceId }}</h3>
          <div class="form-grid">
            <label class="field">
              <span>发票号（租户内唯一）</span>
              <input v-model="draftFor(issuingInvoice).invoiceNo" required placeholder="INV-202612-0002" />
            </label>
            <label class="field">
              <span>开具时间</span>
              <input v-model="draftFor(issuingInvoice).issuedAt" type="datetime-local" required />
            </label>
            <label class="field">
              <span>电子文件引用（可选）</span>
              <input v-model="draftFor(issuingInvoice).fileRef" placeholder="fileRef 或对象存储地址" />
            </label>
          </div>
          <div class="form-actions" style="margin-top: 12px;">
            <button class="btn primary" type="submit" :disabled="saving">确认开具</button>
            <button class="btn" type="button" :disabled="saving" @click="issuingInvoice = null">取消</button>
          </div>
        </form>

        <details style="margin-top: 14px;">
          <summary class="link-btn">申请 / 登记发票</summary>
          <form class="form-grid" style="margin-top: 14px;" @submit.prevent="applyInvoice">
            <label class="field">
              <span>发票类型</span>
              <select v-model="invoiceForm.invoiceType">
                <option v-for="type in INVOICE_TYPES" :key="type.value" :value="type.value">{{ type.label }}</option>
              </select>
            </label>
            <label class="field">
              <span>发票抬头</span>
              <input v-model="invoiceForm.title" required />
            </label>
            <label class="field">
              <span>税号</span>
              <input v-model="invoiceForm.taxNo" required />
            </label>
            <label class="field">
              <span>金额（不含税，字符串）</span>
              <input v-model="invoiceForm.amount" required />
            </label>
            <label class="field">
              <span>税额（字符串）</span>
              <input v-model="invoiceForm.taxAmount" />
            </label>
            <label class="field field-wide">
              <span>备注</span>
              <input v-model="invoiceForm.remark" />
            </label>
            <div class="form-actions">
              <button class="btn primary" type="submit" :disabled="saving">登记开票申请</button>
            </div>
          </form>
        </details>
      </template>
    </section>
  </AdminShell>
</template>
