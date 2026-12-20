<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import PaymentForm from './PaymentForm.vue'
import { apInvoiceActionState } from './actions'
import { apInvoiceStatusMeta, apPaymentMethodLabel, apPaymentStatusMeta, apPrepaymentStatusMeta, apSupplierCategoryLabel, apSupplierStatusMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  invoiceId: { type: String, required: true },
  canWrite: { type: Boolean, default: false },
  canRegister: { type: Boolean, default: false },
  canPayment: { type: Boolean, default: false }
})

const emit = defineEmits(['back', 'changed'])

const detail = ref(null)
const loading = ref(true)
const error = ref('')
const paymentOpen = ref(false)
const saving = ref(false)
const formError = ref('')
const toast = ref('')
let toastTimer = null

const invoice = computed(() => detail.value?.invoice || null)
const supplier = computed(() => detail.value?.supplier || null)
const payments = computed(() => detail.value?.payments || [])
const prepayments = computed(() => detail.value?.prepayments || [])
const timeline = computed(() => detail.value?.timeline || [])

function can(permission) {
  if (permission === 'fin:ap:register') return props.canRegister
  if (permission === 'fin:ap:payment') return props.canPayment
  return props.canWrite
}

const actions = computed(() => (invoice.value ? apInvoiceActionState(invoice.value, { can }) : null))

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    detail.value = await props.client.apInvoice(props.invoiceId)
  } catch (e) {
    detail.value = null
    error.value = e.message || '采购发票详情加载失败'
  } finally {
    loading.value = false
  }
}

async function register() {
  if (!actions.value?.register.allowed) {
    showToast(actions.value?.register.reason || '当前不可登记')
    return
  }
  try {
    await props.client.registerApInvoice(invoice.value.id)
    showToast(`采购发票 ${invoice.value.no} 已登记入账`)
    await load()
    emit('changed', '采购发票已登记入账')
  } catch (e) {
    showToast(e.message || '发票登记失败')
  }
}

async function savePayment(payload) {
  saving.value = true
  formError.value = ''
  try {
    const saved = await props.client.createApPayment(payload)
    paymentOpen.value = false
    showToast(`付款单 ${saved?.no || ''} 已登记`)
    await load()
    emit('changed', '付款单已登记并完成核销')
    return saved
  } catch (e) {
    formError.value = e.message || '付款单保存失败'
    throw e
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="fin-party-detail">
    <div class="fin-detail-bar">
      <button class="fin-btn small" type="button" @click="emit('back')">← 返回采购发票</button>
      <button class="fin-btn small" type="button" @click="load">刷新</button>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载采购发票详情…" />
    <StatusState v-else-if="error" state="error" title="采购发票详情加载失败" :description="error" @retry="load" />

    <template v-else-if="invoice">
      <section class="fin-card">
        <div class="fin-detail-head">
          <div class="fin-detail-title">
            <div class="fin-name-line">
              <h3>{{ invoice.no }}</h3>
              <StatusBadge :label="apInvoiceStatusMeta(invoice.status).label" :tone="apInvoiceStatusMeta(invoice.status).tone" />
              <StatusBadge v-if="invoice.overdue" :label="`逾期 ${invoice.overdueDays} 天`" tone="danger" outline />
            </div>
            <p class="fin-muted">
              {{ invoice.supplierName }} · 供应商发票号 {{ invoice.invoiceNo }} · 开票 {{ invoice.issueDate }} · 到期 {{ invoice.dueDate }}
            </p>
          </div>
          <div class="fin-actions">
            <button
              v-if="actions?.register.visible"
              class="fin-btn primary"
              type="button"
              :disabled="!actions.register.allowed"
              :title="actions.register.reason"
              @click="register"
            >
              登记入账
            </button>
            <button
              v-if="actions?.payment.visible"
              class="fin-btn"
              type="button"
              :disabled="!actions.payment.allowed"
              :title="actions.payment.reason"
              @click="paymentOpen = true"
            >
              登记付款
            </button>
          </div>
        </div>

        <div class="fin-summary-grid">
          <div class="fin-summary-item">
            <span>含税金额</span>
            <b class="fin-num">{{ money(invoice.amount) }}</b>
          </div>
          <div class="fin-summary-item">
            <span>不含税金额</span>
            <b class="fin-num">{{ money(invoice.netAmount) }}</b>
          </div>
          <div class="fin-summary-item">
            <span>税额</span>
            <b class="fin-num">{{ money(invoice.taxAmount) }}</b>
          </div>
          <div class="fin-summary-item is-ok">
            <span>已付款</span>
            <b class="fin-num">{{ money(invoice.paidAmount) }}</b>
          </div>
          <div class="fin-summary-item" :class="{ 'is-danger': invoice.outstanding > 0 && invoice.overdue }">
            <span>未付金额</span>
            <b class="fin-num">{{ money(invoice.outstanding) }}</b>
          </div>
        </div>

        <p v-if="!actions?.register.allowed && actions?.register.visible" class="fin-perm-hint">
          登记入账不可用：{{ actions.register.reason }}。
        </p>
        <p v-if="!actions?.payment.allowed" class="fin-perm-hint">
          登记付款不可用：{{ actions.payment.reason }}。缺少权限时请联系租户管理员授权。
        </p>
      </section>

      <section v-if="supplier" class="fin-card fin-credit-card" :class="{ 'is-warn': supplier.status === 'FROZEN' }">
        <div class="fin-credit-head">
          <span class="fin-strong">供应商往来</span>
          <StatusBadge :label="apSupplierStatusMeta(supplier.status).label" :tone="apSupplierStatusMeta(supplier.status).tone" />
        </div>
        <p class="fin-muted">
          {{ supplier.name }} · {{ apSupplierCategoryLabel(supplier.category) }} · 账期 {{ supplier.paymentTerms }} 天 ·
          应付 {{ money(supplier.payableBalance) }} · 预付 {{ money(supplier.prepaidBalance) }} ·
          逾期 {{ money(supplier.overdueAmount) }}
        </p>
        <p v-if="supplier.status === 'FROZEN'" class="fin-alert-note">该供应商已冻结，付款与核销已禁用，请先解除冻结。</p>
      </section>

      <div class="fin-grid-2">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>发票明细</h3>
              <p class="fin-muted">{{ invoice.memo }}</p>
            </div>
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>商品 / 服务</th>
                  <th class="right">数量</th>
                  <th class="right">单价</th>
                  <th class="right">税率</th>
                  <th class="right">含税金额</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(line, index) in invoice.lines" :key="index">
                  <td>{{ line.name }}</td>
                  <td class="right fin-num">{{ line.qty }}</td>
                  <td class="right fin-num">{{ money(line.unitPrice) }}</td>
                  <td class="right fin-num">{{ line.taxRate }}%</td>
                  <td class="right fin-num">{{ money(line.amount) }}</td>
                </tr>
              </tbody>
              <tfoot>
                <tr>
                  <td colspan="4" class="fin-total-label">合计</td>
                  <td class="right fin-num fin-total-label">{{ money(invoice.amount) }}</td>
                </tr>
              </tfoot>
            </table>
          </div>
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>付款与核销记录</h3>
              <p class="fin-muted">已登记付款单、预付款及核销到本发票的金额。</p>
            </div>
          </div>
          <StatusState v-if="!payments.length && !prepayments.length" state="empty" title="暂无付款记录" description="登记付款或核销预付款后在此展示。" />
          <ul v-else class="fin-record-list">
            <li v-for="item in payments" :key="item.id">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ item.no }}</span>
                <StatusBadge :label="apPaymentStatusMeta(item.status).label" :tone="apPaymentStatusMeta(item.status).tone" />
              </div>
              <p class="fin-muted">
                {{ item.date }} · {{ apPaymentMethodLabel(item.method) }} · 付款 {{ money(item.amount) }}
              </p>
              <p class="fin-muted">
                核销至本发票 {{ money(item.allocations.find(row => row.invoiceId === invoice.id)?.amount || 0) }}
              </p>
            </li>
            <li v-for="item in prepayments" :key="item.id">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ item.no }}（预付款）</span>
                <StatusBadge :label="apPrepaymentStatusMeta(item.status).label" :tone="apPrepaymentStatusMeta(item.status).tone" />
              </div>
              <p class="fin-muted">
                {{ item.date }} · 预付 {{ money(item.amount) }} · 其中核销本发票 {{ money(item.allocations.find(row => row.invoiceId === invoice.id)?.amount || 0) }}
              </p>
            </li>
          </ul>
        </section>
      </div>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>业务时间线</h3>
            <p class="fin-muted">录入、登记、付款与核销的完整轨迹，便于审计追溯。</p>
          </div>
        </div>
        <ul class="fin-timeline">
          <li v-for="(item, index) in timeline" :key="index">
            <span class="fin-timeline-dot" :class="{ done: index === timeline.length - 1 }"></span>
            <div>
              <p class="fin-timeline-title">{{ item.title }}<span class="fin-timeline-who">{{ item.by }}</span></p>
              <p class="fin-timeline-meta fin-muted">{{ item.at }}</p>
            </div>
          </li>
        </ul>
      </section>
    </template>

    <PaymentForm
      v-if="paymentOpen && invoice"
      :suppliers="supplier ? [supplier] : []"
      :invoices="[invoice]"
      :preselect-supplier-id="invoice.supplierId"
      :preselect-invoice-id="invoice.id"
      :preselect-amount="invoice.outstanding"
      :saving="saving"
      :error="formError"
      :submit-handler="savePayment"
      @close="paymentOpen = false"
      @saved="() => {}"
    />

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
