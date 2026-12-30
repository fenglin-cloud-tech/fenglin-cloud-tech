<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import ReceiptForm from './ReceiptForm.vue'
import { arInvoiceActionState } from './actions'
import { arInvoiceStatusMeta, arReceiptMethodLabel, arReceiptStatusMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  invoiceId: { type: String, required: true },
  canWrite: { type: Boolean, default: false },
  canIssue: { type: Boolean, default: false },
  canReceipt: { type: Boolean, default: false }
})

const emit = defineEmits(['back', 'changed'])

const detail = ref(null)
const loading = ref(true)
const error = ref('')
const receiptOpen = ref(false)
const saving = ref(false)
const formError = ref('')
const toast = ref('')
let toastTimer = null

const invoice = computed(() => detail.value?.invoice || null)
const customer = computed(() => detail.value?.customer || null)
const credit = computed(() => detail.value?.credit || null)
const receipts = computed(() => detail.value?.receipts || [])
const timeline = computed(() => detail.value?.timeline || [])

function can(permission) {
  if (permission === 'fin:ar:issue') return props.canIssue
  if (permission === 'fin:ar:receipt') return props.canReceipt
  return props.canWrite
}

const actions = computed(() => (invoice.value ? arInvoiceActionState(invoice.value, { can }) : null))
const overLimit = computed(() => Number(credit.value?.projectedRatio) > 100)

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
    detail.value = await props.client.arInvoice(props.invoiceId)
  } catch (e) {
    detail.value = null
    error.value = e.message || '销售发票详情加载失败'
  } finally {
    loading.value = false
  }
}

async function issue() {
  if (!actions.value?.issue.allowed) {
    showToast(actions.value?.issue.reason || '当前不可开票')
    return
  }
  try {
    await props.client.issueArInvoice(invoice.value.id)
    showToast(`发票 ${invoice.value.no} 已确认开票`)
    await load()
    emit('changed', '销售发票已确认开票')
  } catch (e) {
    showToast(e.message || '开票失败')
  }
}

async function saveReceipt(payload) {
  saving.value = true
  formError.value = ''
  try {
    const saved = await props.client.createArReceipt(payload)
    receiptOpen.value = false
    showToast(`收款单 ${saved?.no || ''} 已登记`)
    await load()
    emit('changed', '收款单已登记并完成核销')
    return saved
  } catch (e) {
    formError.value = e.message || '收款单保存失败'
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
      <button class="fin-btn small" type="button" @click="emit('back')">← 返回销售发票</button>
      <button class="fin-btn small" type="button" @click="load">刷新</button>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载销售发票详情…" />
    <StatusState v-else-if="error" state="error" title="销售发票详情加载失败" :description="error" @retry="load" />

    <template v-else-if="invoice">
      <section class="fin-card">
        <div class="fin-detail-head">
          <div class="fin-detail-title">
            <div class="fin-name-line">
              <h3>{{ invoice.no }}</h3>
              <StatusBadge :label="arInvoiceStatusMeta(invoice.status).label" :tone="arInvoiceStatusMeta(invoice.status).tone" />
              <StatusBadge v-if="invoice.overdue" :label="`逾期 ${invoice.overdueDays} 天`" tone="danger" outline />
            </div>
            <p class="fin-muted">
              {{ invoice.customerName }} · 开票 {{ invoice.issueDate }} · 到期 {{ invoice.dueDate }}
            </p>
          </div>
          <div class="fin-actions">
            <button
              v-if="actions?.issue.visible"
              class="fin-btn primary"
              type="button"
              :disabled="!actions.issue.allowed"
              :title="actions.issue.reason"
              @click="issue"
            >
              确认开票
            </button>
            <button
              v-if="actions?.receipt.visible"
              class="fin-btn"
              type="button"
              :disabled="!actions.receipt.allowed"
              :title="actions.receipt.reason"
              @click="receiptOpen = true"
            >
              登记收款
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
            <span>已收款</span>
            <b class="fin-num">{{ money(invoice.paidAmount) }}</b>
          </div>
          <div class="fin-summary-item" :class="{ 'is-danger': invoice.outstanding > 0 && invoice.overdue }">
            <span>未收金额</span>
            <b class="fin-num">{{ money(invoice.outstanding) }}</b>
          </div>
        </div>

        <p v-if="!actions?.issue.allowed && actions?.issue.visible" class="fin-perm-hint">
          确认开票不可用：{{ actions.issue.reason }}。
        </p>
        <p v-if="!actions?.receipt.allowed" class="fin-perm-hint">
          登记收款不可用：{{ actions.receipt.reason }}。缺少权限时请联系租户管理员授权。
        </p>
      </section>

      <div v-if="credit" class="fin-card fin-credit-card" :class="{ 'is-danger': overLimit, 'is-warn': credit.creditStatus === 'WARNING' && !overLimit }">
        <div class="fin-credit-head">
          <span class="fin-strong">信用额度提示</span>
          <span class="fin-num">已用 {{ money(credit.usedCredit) }} / {{ money(credit.creditLimit) }} · 预计 {{ credit.projectedRatio }}%</span>
        </div>
        <div class="fin-bar-track">
          <span class="fin-bar-fill" :class="`tone-${overLimit ? 'danger' : credit.creditStatus === 'WARNING' ? 'warn' : 'ok'}`" :style="{ width: `${Math.min(100, credit.projectedRatio)}%` }"></span>
        </div>
        <p class="fin-muted">
          <template v-if="overLimit">该客户应收余额已超过信用额度，建议暂停新增赊销并优先催收逾期款项。</template>
          <template v-else-if="credit.creditStatus === 'WARNING'">该客户额度占用接近上限，请关注回款进度。</template>
          <template v-else>该客户信用额度占用正常。</template>
        </p>
      </div>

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
              <h3>收款与核销记录</h3>
              <p class="fin-muted">已登记收款单及其核销到本发票的金额。</p>
            </div>
          </div>
          <StatusState v-if="!receipts.length" state="empty" title="暂无收款记录" description="登记收款后将在核销记录中展示。" />
          <ul v-else class="fin-record-list">
            <li v-for="item in receipts" :key="item.id">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ item.no }}</span>
                <StatusBadge :label="arReceiptStatusMeta(item.status).label" :tone="arReceiptStatusMeta(item.status).tone" />
              </div>
              <p class="fin-muted">
                {{ item.date }} · {{ arReceiptMethodLabel(item.method) }} · 收款 {{ money(item.amount) }}
              </p>
              <p class="fin-muted">
                核销至本发票 {{ money(item.allocations.find(row => row.invoiceId === invoice.id)?.amount || 0) }}
              </p>
            </li>
          </ul>
        </section>
      </div>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>业务时间线</h3>
            <p class="fin-muted">开票、收款与核销的完整轨迹，便于审计追溯。</p>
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

    <ReceiptForm
      v-if="receiptOpen && invoice"
      :customers="customer ? [customer] : []"
      :invoices="[invoice]"
      :preselect-customer-id="invoice.customerId"
      :preselect-invoice-id="invoice.id"
      :preselect-amount="invoice.outstanding"
      :saving="saving"
      :error="formError"
      :submit-handler="saveReceipt"
      @close="receiptOpen = false"
      @saved="() => {}"
    />

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
