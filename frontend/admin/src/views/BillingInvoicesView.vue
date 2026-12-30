<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { api } from '../api'
import { session } from '../store'
import AdminShell from '../components/AdminShell.vue'
import StatusPill from '../components/StatusPill.vue'
import TenantBar from '../components/TenantBar.vue'
import { useTenantSelection } from '../billing/useTenantSelection'
import { INVOICE_STATUSES, invoiceStatusLabel } from '../billing/labels'
import { formatDate, formatDateTime, formatMoney } from '../billing/format'

const INVOICE_TYPE_SHORT = {
  VAT_SPECIAL: '增值税专票',
  VAT_NORMAL: '增值税普票',
  ELECTRONIC: '电子发票'
}

const { tenantId, loading: tenantLoading, loadTenants } = useTenantSelection()

const loading = ref(false)
const error = ref('')
const notice = ref('')
const saving = ref(false)
const statusFilter = ref('')
const invoices = ref([])
const drafts = reactive({})
const issuingInvoice = ref(null)

const filtered = computed(() =>
  statusFilter.value
    ? invoices.value.filter(invoice => invoice.status === statusFilter.value)
    : invoices.value
)

const totals = computed(() => {
  const active = invoices.value.filter(invoice => invoice.status !== 'VOID')
  return {
    count: active.length,
    amount: active.reduce((sum, invoice) => sum + Number(invoice.totalAmount), 0),
    applied: invoices.value.filter(invoice => invoice.status === 'APPLIED').length
  }
})

function normalizeError(e) {
  const details = e.details ? `（${JSON.stringify(e.details)}）` : ''
  return `${e.code ? `[${e.code}] ` : ''}${e.message}${details}`
}

function draftFor(invoice) {
  if (!drafts[invoice.invoiceId]) {
    drafts[invoice.invoiceId] = {
      invoiceNo: '',
      issuedAt: new Date().toISOString().slice(0, 16),
      fileRef: ''
    }
  }
  return drafts[invoice.invoiceId]
}

async function loadInvoices() {
  if (!tenantId.value) {
    return
  }
  loading.value = true
  error.value = ''
  try {
    const page = await api.billingBills(session.token, tenantId.value, { size: 100 })
    const bills = page?.items || page || []
    const details = await Promise.all(
      bills.map(bill => api.billingBill(session.token, bill.billId).catch(() => null))
    )
    const rows = []
    details.filter(Boolean).forEach(bill => {
      const billInvoices = bill.invoices || []
      billInvoices.forEach(invoice => {
        rows.push({
          ...invoice,
          billNo: bill.billNo,
          periodStart: bill.periodStart,
          periodEnd: bill.periodEnd,
          currency: bill.currency
        })
        draftFor(invoice)
      })
    })
    invoices.value = rows.sort((a, b) => new Date(b.appliedAt) - new Date(a.appliedAt))
  } catch (e) {
    invoices.value = []
    error.value = normalizeError(e)
  } finally {
    loading.value = false
  }
}

async function refreshAll() {
  await loadTenants()
  await loadInvoices()
}

function openIssue(invoice) {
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
    notice.value = `发票 ${draft.invoiceNo} 已开具，金额不可再修改`
    issuingInvoice.value = null
    await loadInvoices()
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
    notice.value = '发票已作废'
    await loadInvoices()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

watch(
  tenantId,
  value => {
    if (value) {
      loadInvoices()
    }
  },
  { immediate: true }
)
</script>

<template>
  <AdminShell
    active="invoices"
    title="订阅发票"
    subtitle="平台向租户开具的订阅费发票（与 FIN 域 fin_ar_invoice 无关）。一张账单可开多张发票；累计开票不超过账单未开票金额；开具后金额不可改，只能作废重开。"
  >
    <template #actions>
      <button class="btn" type="button" :disabled="loading" @click="refreshAll">
        {{ loading ? '加载中…' : '刷新发票' }}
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
        <span class="muted">有效发票</span>
        <div class="num">{{ totals.count }}</div>
      </div>
      <div class="stat">
        <span class="muted">价税合计</span>
        <div class="num" style="font-size: 20px;">{{ formatMoney(totals.amount) }}</div>
      </div>
      <div class="stat">
        <span class="muted">待开具</span>
        <div class="num">{{ totals.applied }}</div>
      </div>
      <div class="stat">
        <span class="muted">开票规则</span>
        <div class="num" style="font-size: 15px;">手工录入票号</div>
      </div>
    </div>

    <section class="card">
      <div class="section-head-row">
        <div>
          <h2>发票清单</h2>
          <p class="muted">
            数据来自所选租户账单详情中的 billing_invoice 集合；申请入口在「账单与收款 → 账单详情」。
          </p>
        </div>
        <div class="filter-chips">
          <button class="chip" :class="{ active: statusFilter === '' }" type="button" @click="statusFilter = ''">全部</button>
          <button
            v-for="status in INVOICE_STATUSES"
            :key="status"
            class="chip"
            :class="{ active: statusFilter === status }"
            type="button"
            @click="statusFilter = status"
          >
            {{ invoiceStatusLabel(status) }}
          </button>
        </div>
      </div>

      <div class="table-scroll">
        <table class="invoices-table">
          <thead>
            <tr>
              <th>发票号</th>
              <th>账单</th>
              <th>类型</th>
              <th>抬头 / 税号</th>
              <th>金额</th>
              <th>税额</th>
              <th>价税合计</th>
              <th>状态</th>
              <th>申请 / 开具</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="invoice in filtered" :key="invoice.invoiceId">
              <td class="mono">{{ invoice.invoiceNo || '—' }}</td>
              <td>
                <div class="mono">{{ invoice.billNo }}</div>
                <div class="muted">{{ formatDate(invoice.periodStart) }} 至 {{ formatDate(invoice.periodEnd) }}</div>
              </td>
              <td>{{ INVOICE_TYPE_SHORT[invoice.invoiceType] || invoice.invoiceType }}</td>
              <td>{{ invoice.title }}<div class="muted mono">{{ invoice.taxNo }}</div></td>
              <td>{{ formatMoney(invoice.amount, invoice.currency) }}</td>
              <td>{{ formatMoney(invoice.taxAmount, invoice.currency) }}</td>
              <td>{{ formatMoney(invoice.totalAmount, invoice.currency) }}</td>
              <td><StatusPill kind="invoice" :status="invoice.status" /></td>
              <td>
                <div class="muted">{{ formatDateTime(invoice.appliedAt) }}</div>
                <div v-if="invoice.issuedAt" class="muted">{{ formatDateTime(invoice.issuedAt) }}</div>
              </td>
              <td class="row-actions">
                <button
                  v-if="invoice.status === 'APPLIED'"
                  class="btn small"
                  type="button"
                  :disabled="saving"
                  @click="openIssue(invoice)"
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
            <tr v-if="!filtered.length && !loading">
              <td colspan="10" class="muted empty-cell">
                暂无发票。可在「账单与收款」打开账单详情，登记开票申请后再录入票号开具。
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <form v-if="issuingInvoice" class="action-panel" @submit.prevent="issueInvoice(issuingInvoice)">
        <h3>开具发票 · {{ issuingInvoice.billNo }} · 价税合计 {{ formatMoney(issuingInvoice.totalAmount) }}</h3>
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
    </section>
  </AdminShell>
</template>
