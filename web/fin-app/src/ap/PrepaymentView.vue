<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { apPrepaymentActionState } from './actions'
import { AP_PAYMENT_METHODS, AP_PREPAYMENT_STATUSES, apPaymentMethodLabel, apPrepaymentStatusMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  canPayment: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = reactive({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL' })
const suppliers = ref([])
const formOpen = ref(false)
const saving = ref(false)
const formError = ref('')
const form = reactive({
  supplierId: '',
  date: new Date().toISOString().slice(0, 10),
  amount: 100000,
  method: 'BANK',
  purpose: '',
  memo: ''
})
const applyTarget = ref(null)
const applyInvoices = ref([])
const applyInvoiceId = ref('')
const applyAmount = ref(0)
const applying = ref(false)
const applyError = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.items.length > 0)

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load() {
  list.loading = true
  list.error = ''
  try {
    const data = await props.client.apPrepayments({ ...filters })
    list.items = data?.items || []
    list.total = data?.total || 0
    list.summary = data?.summary || {}
  } catch (e) {
    list.error = e.message || '预付款加载失败'
  } finally {
    list.loading = false
  }
}

async function loadSuppliers() {
  try {
    const data = await props.client.apSuppliers({ size: 200 })
    suppliers.value = data?.items || []
    if (!form.supplierId && suppliers.value.length) {
      form.supplierId = suppliers.value[0].id
    }
  } catch {
    suppliers.value = []
  }
}

function search() {
  filters.keyword = filters.keyword.trim()
  load()
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  load()
}

function openCreate() {
  if (!props.canPayment) {
    return
  }
  formError.value = ''
  formOpen.value = true
}

async function submitCreate() {
  saving.value = true
  formError.value = ''
  try {
    if (!form.supplierId) {
      throw new Error('请选择供应商')
    }
    if (Number(form.amount) <= 0) {
      throw new Error('预付款金额必须大于零')
    }
    const saved = await props.client.createApPrepayment({
      supplierId: form.supplierId,
      date: form.date,
      amount: Number(form.amount),
      method: form.method,
      purpose: form.purpose.trim(),
      memo: form.memo.trim()
    })
    formOpen.value = false
    showToast(`预付款单 ${saved?.no || ''} 已登记`)
    await load()
    emit('changed')
  } catch (e) {
    formError.value = e.message || '预付款保存失败'
  } finally {
    saving.value = false
  }
}

async function openApply(item) {
  const state = apPrepaymentActionState(item, { can: permission => permission === 'fin:ap:payment' && props.canPayment }).apply
  if (!state.allowed) {
    showToast(state.reason)
    return
  }
  applyTarget.value = item
  applyError.value = ''
  applyInvoices.value = []
  applyInvoiceId.value = ''
  try {
    const data = await props.client.apInvoices({ supplierId: item.supplierId, status: 'ALL', size: 100 })
    applyInvoices.value = (data?.items || []).filter(row =>
      row.status !== 'DRAFT' && row.status !== 'VOID' && Number(row.outstanding) > 0)
    if (applyInvoices.value.length) {
      applyInvoiceId.value = applyInvoices.value[0].id
      applyAmount.value = Math.min(item.remaining, applyInvoices.value[0].outstanding)
    }
  } catch {
    applyInvoices.value = []
  }
}

function onApplyInvoiceChange() {
  const invoice = applyInvoices.value.find(item => item.id === applyInvoiceId.value)
  if (invoice && applyTarget.value) {
    applyAmount.value = Math.min(applyTarget.value.remaining, invoice.outstanding)
  }
}

async function submitApply() {
  applying.value = true
  applyError.value = ''
  try {
    const invoice = applyInvoices.value.find(item => item.id === applyInvoiceId.value)
    if (!invoice) {
      throw new Error('请选择需要核销的采购发票')
    }
    if (Number(applyAmount.value) <= 0) {
      throw new Error('核销金额必须大于零')
    }
    await props.client.applyApPrepayment(applyTarget.value.id, {
      allocations: [{ invoiceId: invoice.id, amount: Number(applyAmount.value) }]
    })
    applyTarget.value = null
    showToast('预付款已核销至采购发票')
    await load()
    emit('changed')
  } catch (e) {
    applyError.value = e.message || '预付款核销失败'
  } finally {
    applying.value = false
  }
}

onMounted(() => {
  load()
  loadSuppliers()
})

onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-prepayment">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="预付款单号 / 供应商 / 用途" aria-label="搜索预付款" @keyup.enter="search" />
        </label>
        <label class="fin-field">
          <span>核销状态</span>
          <select v-model="filters.status" aria-label="按核销状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in AP_PREPAYMENT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          共 <b>{{ list.total }}</b> 张 · 预付合计 <b>{{ money(list.summary.amount) }}</b> · 可核销余额 <b>{{ money(list.summary.remaining) }}</b>
        </div>
        <button
          class="fin-btn primary"
          type="button"
          :disabled="!canPayment"
          :title="canPayment ? '' : '缺少 fin:ap:payment 权限'"
          @click="openCreate"
        >
          登记预付款
        </button>
      </div>
      <p v-if="!canPayment" class="fin-perm-hint">登记预付款与核销已禁用：缺少 <code>fin:ap:payment</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载预付款…" />
      <StatusState v-else-if="list.error" state="error" title="预付款加载失败" :description="list.error" @retry="load" />
      <StatusState v-else-if="!hasItems" state="empty" title="暂无预付款" description="登记预付款后可在采购发票中核销。" />

      <template v-else>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>预付款单号</th>
                <th>供应商</th>
                <th>日期</th>
                <th>用途</th>
                <th>方式</th>
                <th class="right">预付款金额</th>
                <th class="right">已核销</th>
                <th class="right">可核销余额</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in list.items" :key="item.id">
                <td>{{ item.no }}</td>
                <td>{{ item.supplierName }}</td>
                <td>{{ item.date }}</td>
                <td>
                  <span class="fin-cell-main">{{ item.purpose || item.memo }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.owner }}</span>
                </td>
                <td>{{ apPaymentMethodLabel(item.method) }}</td>
                <td class="right fin-num">{{ money(item.amount) }}</td>
                <td class="right fin-num">{{ money(item.appliedAmount) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': item.remaining > 0 }">{{ money(item.remaining) }}</td>
                <td><StatusBadge :label="apPrepaymentStatusMeta(item.status).label" :tone="apPrepaymentStatusMeta(item.status).tone" /></td>
                <td class="right">
                  <button
                    v-if="apPrepaymentActionState(item, { can: permission => permission === 'fin:ap:payment' && canPayment }).apply.visible"
                    class="fin-btn small"
                    type="button"
                    :disabled="!apPrepaymentActionState(item, { can: permission => permission === 'fin:ap:payment' && canPayment }).apply.allowed"
                    :title="apPrepaymentActionState(item, { can: permission => permission === 'fin:ap:payment' && canPayment }).apply.reason"
                    @click="openApply(item)"
                  >
                    核销
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
    </section>

    <div v-if="formOpen" class="fin-mask" @click.self="formOpen = false">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="登记预付款">
        <div class="fin-modal-head">
          <div>
            <h3>登记预付款</h3>
            <p class="fin-muted fin-modal-sub">预付款可先登记，后续在采购发票中核销。</p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="formOpen = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field">
              <span>供应商</span>
              <select v-model="form.supplierId" aria-label="选择预付款供应商">
                <option v-for="item in suppliers" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="fin-field">
              <span>付款日期</span>
              <input v-model="form.date" type="date" />
            </label>
            <label class="fin-field">
              <span>预付款金额（元）</span>
              <input v-model.number="form.amount" type="number" min="0" step="100" />
            </label>
            <label class="fin-field">
              <span>付款方式</span>
              <select v-model="form.method">
                <option v-for="item in AP_PAYMENT_METHODS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="fin-field fin-field-wide">
              <span>预付款用途</span>
              <input v-model="form.purpose" type="text" placeholder="如 锁定一季度钢材价格" />
            </label>
            <label class="fin-field fin-field-wide">
              <span>备注</span>
              <input v-model="form.memo" type="text" placeholder="补充说明" />
            </label>
          </div>
          <p v-if="formError" class="fin-form-error">{{ formError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="formOpen = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="saving" @click="submitCreate">
            {{ saving ? '保存中…' : '保存预付款' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="applyTarget" class="fin-mask" @click.self="applyTarget = null">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="预付款核销">
        <div class="fin-modal-head">
          <div>
            <h3>预付款核销</h3>
            <p class="fin-muted fin-modal-sub">
              {{ applyTarget.no }} · 可核销余额 {{ money(applyTarget.remaining) }}
            </p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="applyTarget = null">×</button>
        </div>
        <div class="fin-modal-body">
          <StatusState v-if="!applyInvoices.length" state="empty" title="暂无可核销采购发票" description="该供应商当前没有未付清的采购发票。" />
          <template v-else>
            <div class="fin-form-grid">
              <label class="fin-field fin-field-wide">
                <span>核销发票</span>
                <select v-model="applyInvoiceId" aria-label="选择核销发票" @change="onApplyInvoiceChange">
                  <option v-for="item in applyInvoices" :key="item.id" :value="item.id">
                    {{ item.no }} · 未付 {{ money(item.outstanding) }}
                  </option>
                </select>
              </label>
              <label class="fin-field">
                <span>核销金额（元）</span>
                <input v-model.number="applyAmount" type="number" min="0" step="100" />
              </label>
            </div>
          </template>
          <p v-if="applyError" class="fin-form-error">{{ applyError }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="applyTarget = null">取消</button>
          <button class="fin-btn primary" type="button" :disabled="applying || !applyInvoices.length" @click="submitApply">
            {{ applying ? '核销中…' : '确认核销' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
