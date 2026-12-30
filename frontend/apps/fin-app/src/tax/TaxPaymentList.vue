<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { taxPaymentActionState } from './actions'
import {
  TAX_PAYMENT_METHODS,
  TAX_PAYMENT_STATUSES,
  TAX_PAYMENT_TYPES,
  taxPaymentMethodLabel,
  taxPaymentStatusMeta,
  taxPaymentTypeLabel
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ period: '', status: 'ALL' })
const periods = ref([])
const payTarget = ref(null)
const payForm = ref({ comment: '' })
const paying = ref(false)
const payError = ref('')
const createOpen = ref(false)
const createForm = ref({ summaryId: '', taxType: 'VAT', amount: 0, paymentDate: '2026-12-18', referenceNo: '' })
const createError = ref('')
const creating = ref(false)
const filedSummaries = ref([])
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)
const realMode = computed(() => props.client?.mock === false)

function can(permission) {
  return permission === 'fin:tax:write' ? props.canWrite : false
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
    const data = await props.client.taxPayments(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '税款记录加载失败' }
  }
}

async function loadPeriods() {
  try {
    const data = await props.client.taxPeriods()
    periods.value = data?.items || []
  } catch {
    periods.value = []
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { period: '', status: 'ALL' }
  load()
}

function openPay(item) {
  const state = taxPaymentActionState(item, { can }).pay
  if (!state.visible) {
    showToast(state.reason)
    return
  }
  if (!state.allowed) {
    showToast(state.reason)
    return
  }
  payTarget.value = item
  payForm.value = { comment: '' }
  payError.value = ''
}

async function submitPay() {
  if (!payTarget.value) {
    return
  }
  paying.value = true
  payError.value = ''
  try {
    await props.client.payTax(payTarget.value.id, payForm.value)
    showToast(`${taxPaymentTypeLabel(payTarget.value.taxType)}已缴纳 ${money(payTarget.value.amount)} 元`)
    payTarget.value = null
    await load()
    emit('changed', '')
  } catch (e) {
    payError.value = e.message || '税款缴纳失败'
  } finally {
    paying.value = false
  }
}

async function openCreate() {
  createError.value = ''
  creating.value = false
  try {
    const data = await props.client.taxSummaries()
    filedSummaries.value = (data?.items || []).filter(item =>
      ['FILED', 'PARTIALLY_PAID'].includes(item.status))
  } catch {
    filedSummaries.value = []
  }
  const first = filedSummaries.value[0]
  createForm.value = {
    summaryId: first?.id || '',
    taxType: 'VAT',
    amount: first?.vatPayable || 0,
    paymentDate: '2026-12-18',
    referenceNo: ''
  }
  createOpen.value = true
}

function onSummaryChange(summaryId) {
  const summary = filedSummaries.value.find(item => item.id === summaryId)
  const amountMap = {
    VAT: summary?.vatPayable || 0,
    SURTAX: summary?.surtaxAmount || 0,
    CIT: summary?.citAmount || 0
  }
  createForm.value.amount = amountMap[createForm.value.taxType] || 0
}

async function submitCreate() {
  if (!createForm.value.summaryId) {
    createError.value = '请选择已申报的汇总期间'
    return
  }
  if (!(Number(createForm.value.amount) > 0)) {
    createError.value = '缴款金额必须大于 0'
    return
  }
  creating.value = true
  createError.value = ''
  try {
    await props.client.createTaxPayment({
      summaryId: createForm.value.summaryId,
      taxType: createForm.value.taxType,
      amount: Number(createForm.value.amount),
      paymentDate: createForm.value.paymentDate,
      method: createForm.value.method || 'TIPS',
      referenceNo: createForm.value.referenceNo || null
    })
    createOpen.value = false
    showToast('缴款单已登记，请在列表中确认缴纳')
    await load()
    emit('changed', '')
  } catch (e) {
    createError.value = e.message || '缴款单登记失败'
  } finally {
    creating.value = false
  }
}

onMounted(() => {
  load()
  loadPeriods()
})
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>所属期</span>
          <select v-model="filters.period" aria-label="按所属期筛选税款">
            <option value="">全部期间</option>
            <option v-for="item in periods" :key="item.id" :value="item.id">{{ item.name || item.id }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>缴纳状态</span>
          <select v-model="filters.status" aria-label="按缴纳状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in TAX_PAYMENT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          待缴 <b>{{ list.summary.pending || 0 }}</b> 笔 · 待缴金额 <b class="fin-danger-text">{{ money(list.summary.pendingAmount) }}</b> · 已缴 <b>{{ list.summary.paid || 0 }}</b> 笔 · 逾期 <b>{{ list.summary.overdue || 0 }}</b> 笔
        </div>
        <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
          {{ canWrite ? '可办理缴纳' : '只读（缺少 fin:tax:write）' }}
        </span>
        <button v-if="realMode" class="fin-btn primary" type="button" :disabled="!canWrite" :title="canWrite ? '' : '缺少 fin:tax:write 权限'" @click="openCreate">
          登记缴款
        </button>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">税款缴纳已禁用：缺少 <code>fin:tax:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载税款记录…" />
      <StatusState v-else-if="list.error" state="error" title="税款记录加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="没有符合条件的税款记录"
        description="调整筛选条件，或切换所属期查看历史缴税记录。"
      />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>税款编号</th>
              <th>税种 / 所属期</th>
              <th>申报期限</th>
              <th class="right">应缴金额</th>
              <th>状态</th>
              <th>缴纳信息</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.memo }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ taxPaymentTypeLabel(item.taxType) }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.period }}</span>
              </td>
              <td>
                <span class="fin-cell-main" :class="{ 'fin-danger-text': item.status === 'OVERDUE' }">{{ item.dueDate }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.status === 'OVERDUE' ? '已逾期，请尽快补缴' : '申报期限内' }}</span>
              </td>
              <td class="right fin-num">{{ money(item.amount) }}</td>
              <td><StatusBadge :label="taxPaymentStatusMeta(item.status).label" :tone="taxPaymentStatusMeta(item.status).tone" /></td>
              <td>
                <span class="fin-cell-main">{{ item.paidAt || '—' }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.paidAt ? `${taxPaymentMethodLabel(item.method)} · ${item.voucherNo}` : '待缴纳' }}</span>
              </td>
              <td class="right">
                <button
                  v-if="taxPaymentActionState(item, { can }).pay.visible"
                  class="fin-btn small"
                  type="button"
                  :disabled="!taxPaymentActionState(item, { can }).pay.allowed"
                  :title="taxPaymentActionState(item, { can }).pay.reason"
                  @click="openPay(item)"
                >
                  缴税
                </button>
                <span v-else class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="payTarget" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="缴纳税款">
        <div class="fin-modal-head">
          <div>
            <h3>缴纳 {{ taxPaymentTypeLabel(payTarget.taxType) }}</h3>
            <p class="fin-modal-sub fin-muted">{{ payTarget.no }} · {{ payTarget.period }} · 应缴 {{ money(payTarget.amount) }} 元</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="payTarget = null">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field fin-field-wide">
              <span>缴款说明</span>
              <input v-model="payForm.comment" type="text" placeholder="银行回单号 / 缴款说明（契约 ActionRequest.comment）" />
            </label>
          </div>
          <p class="fin-muted">凭证日期取缴款单登记日期（{{ payTarget.dueDate || payTarget.paidAt }}），确认后生成缴纳凭证并登记台账借方。</p>
          <p v-if="payTarget.status === 'OVERDUE'" class="fin-form-error">该笔税款已逾期，缴纳时可能产生滞纳金。</p>
          <p v-if="payError" class="fin-form-error">{{ payError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="payTarget = null">取消</button>
          <button class="fin-btn primary" type="button" :disabled="paying" @click="submitPay">
            {{ paying ? '缴纳中…' : '确认缴纳' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="createOpen" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="登记缴款单">
        <div class="fin-modal-head">
          <div>
            <h3>登记缴款单</h3>
            <p class="fin-modal-sub fin-muted">按已申报汇总登记缴款单，确认缴纳后生成「借应交税费 / 贷银行存款」凭证。</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="createOpen = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field fin-field-wide">
              <span>申报汇总</span>
              <select :value="createForm.summaryId" @change="onSummaryChange($event.target.value)">
                <option v-for="item in filedSummaries" :key="item.id" :value="item.id">
                  {{ item.period }} · {{ item.status === 'PAID' ? '已缴清' : '已申报' }} · 应纳增值税 {{ money(item.vatPayable) }}
                </option>
              </select>
            </label>
            <label class="fin-field">
              <span>税种</span>
              <select v-model="createForm.taxType" @change="onSummaryChange(createForm.summaryId)">
                <option v-for="item in TAX_PAYMENT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>缴款金额</span>
              <input v-model.number="createForm.amount" type="number" min="0" step="0.01" />
            </label>
            <label class="fin-field">
              <span>缴纳方式</span>
              <select v-model="createForm.method">
                <option v-for="item in TAX_PAYMENT_METHODS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>缴款日期</span>
              <input v-model="createForm.paymentDate" type="date" />
            </label>
            <label class="fin-field fin-field-wide">
              <span>缴款凭证号</span>
              <input v-model="createForm.referenceNo" type="text" placeholder="银行回单号" />
            </label>
          </div>
          <p v-if="createError" class="fin-form-error">{{ createError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="createOpen = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="creating" @click="submitCreate">
            {{ creating ? '登记中…' : '登记缴款单' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
