<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import { CLN_PERMISSIONS, chargeActionState } from '../permissions'
import {
  CHARGE_STATUSES,
  INSURANCE_CATEGORIES,
  MEDICAL_ITEM_CATEGORIES,
  PAY_METHODS
} from '../constants'
import { currency, dateText, dateTimeText, today } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  can: { type: Function, required: true },
  org: { type: Object, required: true },
  focus: { type: Object, default: () => ({}) },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['navigate', 'notify'])

const canCharge = computed(() => props.can(CLN_PERMISSIONS.FIN_CHARGE))
const canWrite = computed(() => props.can(CLN_PERMISSIONS.FIN_WRITE))
const canApproveRefund = computed(() => props.can(CLN_PERMISSIONS.FIN_REFUND_APPROVE))

const view = ref('desk')

const desk = reactive({
  chargeId: '',
  charge: null,
  loading: false,
  error: '',
  preview: null,
  previewing: false,
  previewRegion: '',
  previewPolicy: '',
  payments: [{ method: 'CASH', amount: '', transactionNo: '' }],
  invoiceRequested: true,
  remark: '',
  paying: false,
  result: null,
  refunds: []
})

const charges = reactive({
  items: [],
  loading: false,
  error: '',
  status: 'ALL',
  keyword: '',
  hint: ''
})

const create = reactive({
  open: false,
  visitId: '',
  patientId: '',
  lines: [],
  itemKeyword: '',
  items: [],
  itemsLoading: false,
  error: '',
  submitting: false
})

const items = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  keyword: '',
  category: 'ALL',
  status: 'ACTIVE',
  createOpen: false,
  createForm: {
    itemCode: '',
    itemName: '',
    category: 'LAB',
    spec: '',
    unit: '次',
    currentPrice: 0,
    insuranceCategory: 'A',
    taxRate: 0
  },
  priceOpen: false,
  priceTarget: null,
  priceForm: { price: 0, effectiveFrom: today() },
  submitting: false
})

const dayClose = reactive({
  list: [],
  loading: false,
  error: '',
  closeDate: today(),
  cashierId: '',
  submitting: false,
  result: null,
  hint: ''
})

const refundDialog = reactive({
  open: false,
  amount: '',
  reason: '',
  refundMethod: 'ORIGINAL',
  submitting: false,
  error: ''
})

const cancelDialog = reactive({
  open: false,
  reason: '',
  submitting: false,
  error: ''
})

const chargeState = computed(() => chargeActionState(desk.charge || {}, { can: props.can }))
const pendingPayAmount = computed(() =>
  desk.payments.reduce((sum, item) => sum + (Number(item.amount) || 0), 0)
)
const payBalanced = computed(
  () =>
    Math.abs(pendingPayAmount.value - Number(desk.charge?.selfPayAmount || 0)) < 0.01
)

async function loadCharge(chargeId) {
  if (!chargeId) {
    return
  }
  desk.loading = true
  desk.error = ''
  desk.result = null
  desk.preview = null
  try {
    desk.charge = await props.client.getCharge(chargeId)
    desk.chargeId = chargeId
    desk.payments = [
      { method: 'CASH', amount: Number(desk.charge.selfPayAmount || 0).toFixed(2), transactionNo: '' }
    ]
    if (props.client.mock) {
      desk.refunds = await props.client.supplement.listRefunds({ chargeId })
    }
  } catch (error) {
    desk.charge = null
    desk.error = error.message || '收费单加载失败'
  } finally {
    desk.loading = false
  }
}

async function previewCharge() {
  if (!desk.charge) {
    return
  }
  desk.previewing = true
  desk.error = ''
  try {
    desk.preview = await props.client.previewCharge(desk.charge.chargeId, {
      regionCode: desk.previewRegion,
      policyVersion: desk.previewPolicy
    })
    const selfPay = Number(desk.preview.selfPayAmount || 0)
    desk.payments = [
      { method: 'CASH', amount: selfPay.toFixed(2), transactionNo: '' }
    ]
    emit('notify', '试算完成')
  } catch (error) {
    desk.error = error.message || '试算失败'
  } finally {
    desk.previewing = false
  }
}

function addPayment() {
  desk.payments.push({ method: 'WECHAT', amount: '', transactionNo: '' })
}

function removePayment(index) {
  desk.payments.splice(index, 1)
  if (!desk.payments.length) {
    addPayment()
  }
}

async function pay() {
  if (!desk.charge) {
    return
  }
  if (!payBalanced.value) {
    desk.error = `支付合计 ${pendingPayAmount.value.toFixed(2)} 与应收自付 ${Number(
      desk.charge.selfPayAmount
    ).toFixed(2)} 不一致`
    return
  }
  desk.paying = true
  desk.error = ''
  try {
    const result = await props.client.payCharge(desk.charge.chargeId, {
      payments: desk.payments,
      invoiceRequested: desk.invoiceRequested,
      remark: desk.remark
    })
    desk.result = result
    emit('notify', `收费完成：${result.chargeNo}，实收 ${currency(result.paidAmount)}`)
    await loadCharge(desk.charge.chargeId)
    if (view.value === 'list') {
      await loadCharges()
    }
  } catch (error) {
    desk.error = error.message || '收款失败'
  } finally {
    desk.paying = false
  }
}

function openCreate() {
  create.open = true
  create.visitId = desk.charge?.visitId || ''
  create.patientId = desk.charge?.patientId || ''
  create.lines = []
  create.error = ''
  loadCreateItems()
}

async function loadCreateItems() {
  create.itemsLoading = true
  try {
    const page = await props.client.listMedicalItems({
      keyword: create.itemKeyword,
      status: 'ACTIVE',
      size: 100
    })
    create.items = page.items
  } catch (error) {
    create.error = error.message || '收费项目加载失败'
  } finally {
    create.itemsLoading = false
  }
}

function addCreateLine(item) {
  const existing = create.lines.find(line => line.itemId === item.itemId)
  if (existing) {
    existing.quantity += 1
    return
  }
  create.lines.push({
    itemId: item.itemId,
    itemName: item.itemName,
    unitPrice: item.currentPrice,
    unit: item.unit,
    quantity: 1
  })
}

async function submitCreate() {
  if (!create.visitId && !create.patientId) {
    create.error = '请填写就诊标识或患者标识'
    return
  }
  if (!create.lines.length) {
    create.error = '至少添加一条收费明细'
    return
  }
  create.submitting = true
  create.error = ''
  try {
    const charge = await props.client.createCharge({
      visitId: create.visitId,
      patientId: create.patientId,
      source: create.visitId ? 'OUTPATIENT' : 'REGISTRATION',
      lines: create.lines.map(line => ({ itemId: line.itemId, quantity: line.quantity }))
    })
    create.open = false
    emit('notify', `收费单已创建：${charge.chargeNo}`)
    await loadCharge(charge.chargeId)
  } catch (error) {
    create.error = error.message || '收费单创建失败'
  } finally {
    create.submitting = false
  }
}

async function loadCharges() {
  charges.loading = true
  charges.error = ''
  charges.hint = ''
  try {
    if (props.client.mock) {
      const page = await props.client.supplement.listCharges({
        status: charges.status === 'ALL' ? '' : charges.status,
        keyword: charges.keyword,
        size: 100
      })
      charges.items = page.items
    } else {
      charges.items = []
      charges.hint =
        '收费单列表不在 OpenAPI 契约内：真实模式请粘贴收费单标识查询，或从挂号/结束就诊返回的 chargeId 进入。'
    }
  } catch (error) {
    charges.error = error.message || '收费单列表加载失败'
  } finally {
    charges.loading = false
  }
}

async function loadItems(page = items.page) {
  items.loading = true
  items.error = ''
  try {
    const data = await props.client.listMedicalItems({
      keyword: items.keyword,
      category: items.category === 'ALL' ? '' : items.category,
      status: items.status,
      page,
      size: items.size
    })
    items.items = data.items
    items.total = data.total
    items.page = data.page
  } catch (error) {
    items.error = error.message || '收费项目加载失败'
  } finally {
    items.loading = false
  }
}

async function submitItem() {
  items.submitting = true
  items.error = ''
  try {
    await props.client.createMedicalItem({
      ...items.createForm,
      currentPrice: Number(items.createForm.currentPrice),
      taxRate: Number(items.createForm.taxRate)
    })
    emit('notify', '收费项目已创建')
    items.createOpen = false
    await loadItems(1)
  } catch (error) {
    items.error = error.message || '收费项目创建失败'
  } finally {
    items.submitting = false
  }
}

function openPrice(item) {
  items.priceOpen = true
  items.priceTarget = item
  items.priceForm = { price: item.currentPrice, effectiveFrom: today() }
}

async function submitPrice() {
  items.submitting = true
  items.error = ''
  try {
    await props.client.createMedicalItemPrice(items.priceTarget.itemId, items.priceForm)
    emit('notify', `调价完成：${items.priceTarget.itemName}`)
    items.priceOpen = false
    await loadItems(items.page)
  } catch (error) {
    items.error = error.message || '调价失败'
  } finally {
    items.submitting = false
  }
}

function openRefund() {
  refundDialog.open = true
  refundDialog.amount = Number(
    Number(desk.charge?.paidAmount || 0) - Number(desk.charge?.refundedAmount || 0)
  ).toFixed(2)
  refundDialog.reason = ''
  refundDialog.refundMethod = 'ORIGINAL'
  refundDialog.error = ''
}

async function submitRefund() {
  if (!refundDialog.reason.trim()) {
    refundDialog.error = '请填写退费原因'
    return
  }
  refundDialog.submitting = true
  refundDialog.error = ''
  try {
    const refund = await props.client.createRefund(desk.charge.chargeId, {
      amount: Number(refundDialog.amount),
      reason: refundDialog.reason,
      refundMethod: refundDialog.refundMethod
    })
    emit('notify', `退费单已发起：${refund.refundNo}，状态 ${refund.status}`)
    refundDialog.open = false
    await loadCharge(desk.charge.chargeId)
  } catch (error) {
    refundDialog.error = error.message || '退费发起失败'
  } finally {
    refundDialog.submitting = false
  }
}

async function approveRefund(refund, approved) {
  try {
    await props.client.approveRefund(refund.refundId, {
      approved,
      comment: approved ? '同意退费' : '资料不全驳回'
    })
    emit('notify', approved ? '退费已审批通过' : '退费已驳回')
    await loadCharge(desk.charge.chargeId)
  } catch (error) {
    emit('notify', error.message || '退费审批失败')
  }
}

async function issueInvoice() {
  try {
    await props.client.issueInvoice(desk.charge.chargeId, { invoiceType: 'ELECTRONIC' })
    emit('notify', '电子票据已开具')
    await loadCharge(desk.charge.chargeId)
  } catch (error) {
    emit('notify', error.message || '开票失败')
  }
}

function openCancel() {
  cancelDialog.open = true
  cancelDialog.reason = ''
  cancelDialog.error = ''
}

async function submitCancelCharge() {
  if (!cancelDialog.reason.trim()) {
    cancelDialog.error = '请填写作废原因'
    return
  }
  cancelDialog.submitting = true
  cancelDialog.error = ''
  try {
    await props.client.cancelCharge(desk.charge.chargeId, { reason: cancelDialog.reason })
    emit('notify', '收费单已作废')
    cancelDialog.open = false
    await loadCharge(desk.charge.chargeId)
  } catch (error) {
    cancelDialog.error = error.message || '作废失败'
  } finally {
    cancelDialog.submitting = false
  }
}

async function createDayClose() {
  if (!dayClose.cashierId.trim()) {
    dayClose.error = '请填写收费员标识'
    return
  }
  dayClose.submitting = true
  dayClose.error = ''
  try {
    dayClose.result = await props.client.createDayClose({
      closeDate: dayClose.closeDate,
      cashierId: dayClose.cashierId
    })
    emit('notify', `日结完成：${dayClose.result.closeNo}`)
    await loadDayCloses()
  } catch (error) {
    dayClose.error = error.message || '日结失败'
  } finally {
    dayClose.submitting = false
  }
}

async function loadDayCloses() {
  dayClose.loading = true
  dayClose.error = ''
  dayClose.hint = ''
  try {
    if (props.client.mock) {
      const page = await props.client.supplement.listDayCloses({ size: 50 })
      dayClose.list = page.items
    } else {
      dayClose.list = []
      dayClose.hint = '日结单列表不在 OpenAPI 契约内；真实模式请通过日结单标识查询。'
    }
  } catch (error) {
    dayClose.error = error.message || '日结单加载失败'
  } finally {
    dayClose.loading = false
  }
}

watch(view, key => {
  if (key === 'list') {
    loadCharges()
  }
  if (key === 'items') {
    loadItems(1)
  }
  if (key === 'dayclose') {
    loadDayCloses()
  }
})

watch(
  () => props.focus,
  focus => {
    if (focus?.tab === 'charge' && focus.chargeId) {
      view.value = 'desk'
      loadCharge(focus.chargeId)
    }
  },
  { deep: true }
)

onMounted(() => {
  desk.previewRegion = ''
  dayClose.cashierId = props.userName || ''
  if (props.focus?.chargeId) {
    loadCharge(props.focus.chargeId)
  }
})
</script>

<template>
  <section class="cln-view">
    <div class="cln-subnav">
      <button type="button" :class="{ active: view === 'desk' }" @click="view = 'desk'">收费台</button>
      <button type="button" :class="{ active: view === 'list' }" @click="view = 'list'">待收费 / 已收费</button>
      <button type="button" :class="{ active: view === 'items' }" @click="view = 'items'">收费项目与价表</button>
      <button type="button" :class="{ active: view === 'dayclose' }" @click="view = 'dayclose'">日结</button>
    </div>

    <template v-if="view === 'desk'">
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>收费台</h3>
            <p class="cln-muted">支持按收费单标识调单、新建收费单、试算、混合支付、退费与开票。</p>
          </div>
          <div class="cln-inline">
            <input v-model="desk.chargeId" class="cln-input-inline" type="text" placeholder="收费单标识" />
            <button class="cln-btn small" type="button" @click="loadCharge(desk.chargeId)">调单</button>
            <button v-if="canCharge" class="cln-btn small primary" type="button" @click="openCreate">新建收费单</button>
          </div>
        </header>

        <div v-if="desk.error" class="cln-alert danger">{{ desk.error }}</div>
        <div v-if="desk.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!desk.charge" class="cln-empty">
          输入收费单标识调单；或在「待收费 / 已收费」中演示模式选择单据。挂号与结束就诊也会返回 chargeId。
        </div>
        <template v-else>
          <div class="cln-charge-head">
            <div>
              <span class="cln-kicker">{{ desk.charge.chargeNo }}</span>
              <h4>{{ desk.charge.patientName || desk.charge.patientId }}</h4>
              <p class="cln-muted">
                就诊 {{ desk.charge.visitId || '—' }} · 开单版本 {{ desk.charge.version }}
              </p>
            </div>
            <div class="cln-inline">
              <StatusBadge :value="desk.charge.status" kind="CHARGE_STATUSES" />
              <StatusBadge :value="desk.charge.invoiceStatus" kind="INVOICE_STATUSES" />
            </div>
          </div>

          <div class="cln-money-grid">
            <div><span>合计</span><strong>{{ currency(desk.charge.totalAmount) }}</strong></div>
            <div><span>医保基金</span><strong>{{ currency(desk.charge.insuranceAmount) }}</strong></div>
            <div><span>个人自付</span><strong class="cln-danger-text">{{ currency(desk.charge.selfPayAmount) }}</strong></div>
            <div><span>已收</span><strong>{{ currency(desk.charge.paidAmount) }}</strong></div>
            <div><span>已退</span><strong>{{ currency(desk.charge.refundedAmount) }}</strong></div>
          </div>

          <table class="cln-table">
            <thead>
              <tr><th>项目</th><th class="num">数量</th><th class="num">单价</th><th class="num">金额</th><th>医保类别</th><th>自付比例</th><th>状态</th></tr>
            </thead>
            <tbody>
              <tr v-for="line in desk.charge.lines" :key="line.lineId">
                <td>{{ line.itemName }}</td>
                <td class="num">{{ line.quantity }}</td>
                <td class="num">{{ currency(line.unitPrice) }}</td>
                <td class="num">{{ currency(line.amount) }}</td>
                <td><StatusBadge :value="line.insuranceCategory" kind="INSURANCE_CATEGORIES" /></td>
                <td class="num">{{ Math.round(Number(line.selfPayRatio) * 100) }}%</td>
                <td><StatusBadge :value="line.status" kind="CHARGE_LINE_STATUSES" /></td>
              </tr>
            </tbody>
          </table>

          <div class="cln-split">
            <div class="cln-pane">
              <h4 class="cln-sub-title">试算与支付</h4>
              <div class="cln-form grid-2">
                <label class="cln-field"><span>医保地区编码</span><input v-model="desk.previewRegion" type="text" placeholder="按本地政策配置" /></label>
                <label class="cln-field"><span>政策版本</span><input v-model="desk.previewPolicy" type="text" placeholder="如 2026.1" /></label>
              </div>
              <div class="cln-inline">
                <button class="cln-btn small" type="button" :disabled="!chargeState.preview.allowed || desk.previewing" @click="previewCharge">
                  {{ desk.previewing ? '试算中…' : '收费试算' }}
                </button>
              </div>

              <div v-if="desk.preview" class="cln-preview-panel">
                <div class="cln-money-grid">
                  <div><span>合计</span><strong>{{ currency(desk.preview.totalAmount) }}</strong></div>
                  <div><span>基金</span><strong>{{ currency(desk.preview.insuranceAmount) }}</strong></div>
                  <div><span>个人账户</span><strong>{{ currency(desk.preview.personalAccountAmount) }}</strong></div>
                  <div><span>自付</span><strong>{{ currency(desk.preview.selfPayAmount) }}</strong></div>
                  <div><span>尾差</span><strong>{{ currency(desk.preview.roundingAdjustment) }}</strong></div>
                </div>
              </div>

              <h4 class="cln-sub-title">混合支付</h4>
              <div v-for="(payment, index) in desk.payments" :key="index" class="cln-payment-row">
                <select v-model="payment.method">
                  <option v-for="item in PAY_METHODS" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
                <input v-model="payment.amount" type="number" step="0.01" placeholder="金额" />
                <input v-model="payment.transactionNo" type="text" placeholder="交易号（可选）" />
                <button class="cln-btn tiny" type="button" @click="removePayment(index)">删除</button>
              </div>
              <div class="cln-inline" style="margin-top: 8px;">
                <button class="cln-btn tiny" type="button" @click="addPayment">增加支付方式</button>
                <span class="cln-muted">
                  支付合计 {{ currency(pendingPayAmount) }} / 应收自付 {{ currency(desk.charge.selfPayAmount) }}
                  <span v-if="!payBalanced" class="cln-danger-text">（需一致）</span>
                </span>
              </div>
              <label class="cln-check" style="margin-top: 8px;">
                <input v-model="desk.invoiceRequested" type="checkbox" />
                收款同时开具电子票据
              </label>
              <label class="cln-field">
                <span>备注</span>
                <input v-model="desk.remark" type="text" />
              </label>
              <div class="cln-form-actions">
                <button class="cln-btn small primary" type="button" :disabled="!chargeState.pay.allowed || desk.paying" @click="pay">
                  {{ desk.paying ? '收款中…' : '确认收款' }}
                </button>
                <button class="cln-btn small" type="button" :disabled="!chargeState.refund.allowed" @click="openRefund">发起退费</button>
                <button class="cln-btn small" type="button" :disabled="!chargeState.invoice.allowed" @click="issueInvoice">开票</button>
                <button class="cln-btn small" type="button" :disabled="!chargeState.cancel.allowed" @click="openCancel">作废</button>
              </div>
              <p v-if="!chargeState.pay.allowed" class="cln-muted">{{ chargeState.pay.reason }}</p>

              <div v-if="desk.result" class="cln-receipt">
                <header><span>收费凭条</span><StatusBadge :value="desk.result.status" kind="CHARGE_STATUSES" /></header>
                <strong class="cln-receipt-no">{{ desk.result.chargeNo }}</strong>
                <dl class="cln-detail-grid">
                  <div><dt>实收</dt><dd>{{ currency(desk.result.paidAmount) }}</dd></div>
                  <div><dt>基金</dt><dd>{{ currency(desk.result.insuranceAmount) }}</dd></div>
                  <div><dt>自付</dt><dd>{{ currency(desk.result.selfPayAmount) }}</dd></div>
                  <div><dt>票据</dt><dd>{{ desk.result.invoice.invoiceNo || desk.result.invoice.status }}</dd></div>
                  <div><dt>时间</dt><dd>{{ dateTimeText(desk.result.paidAt) }}</dd></div>
                </dl>
              </div>
            </div>

            <div class="cln-pane">
              <h4 class="cln-sub-title">退费记录</h4>
              <div v-if="!desk.refunds.length" class="cln-empty">暂无退费单。</div>
              <table v-else class="cln-table compact">
                <thead><tr><th>退费单</th><th class="num">金额</th><th>状态</th><th>操作</th></tr></thead>
                <tbody>
                  <tr v-for="refund in desk.refunds" :key="refund.refundId">
                    <td class="mono">{{ refund.refundNo }}</td>
                    <td class="num">{{ currency(refund.amount) }}</td>
                    <td><StatusBadge :value="refund.status" kind="REFUND_STATUSES" /></td>
                    <td>
                      <div v-if="canApproveRefund && refund.status === 'PENDING_APPROVAL'" class="cln-inline">
                        <button class="cln-btn tiny primary" type="button" @click="approveRefund(refund, true)">通过</button>
                        <button class="cln-btn tiny" type="button" @click="approveRefund(refund, false)">驳回</button>
                      </div>
                      <span v-else class="cln-muted">—</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </template>
      </article>
    </template>

    <template v-else-if="view === 'list'">
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>待收费 / 已收费</h3>
            <p class="cln-muted">演示模式展示全部收费单；真实模式支持按标识精确调单。</p>
          </div>
          <div class="cln-inline">
            <input v-model="charges.keyword" class="cln-input-inline" type="search" placeholder="单号 / 患者" />
            <select v-model="charges.status" class="cln-input-inline" @change="loadCharges">
              <option value="ALL">全部状态</option>
              <option v-for="item in CHARGE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
            <button class="cln-btn small" type="button" @click="loadCharges">刷新</button>
          </div>
        </header>
        <div v-if="charges.hint" class="cln-alert info">{{ charges.hint }}</div>
        <div v-if="charges.error" class="cln-alert danger">{{ charges.error }}</div>
        <div v-if="charges.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!charges.items.length" class="cln-empty">暂无收费单。</div>
        <table v-else class="cln-table clickable">
          <thead>
            <tr><th>收费单</th><th>患者</th><th class="num">合计</th><th class="num">基金</th><th class="num">自付</th><th>状态</th><th>票据</th></tr>
          </thead>
          <tbody>
            <tr v-for="charge in charges.items" :key="charge.chargeId" @click="view = 'desk'; loadCharge(charge.chargeId)">
              <td class="mono">{{ charge.chargeNo }}</td>
              <td>{{ charge.patientName || charge.patientId }}</td>
              <td class="num">{{ currency(charge.totalAmount) }}</td>
              <td class="num">{{ currency(charge.insuranceAmount) }}</td>
              <td class="num">{{ currency(charge.selfPayAmount) }}</td>
              <td><StatusBadge :value="charge.status" kind="CHARGE_STATUSES" /></td>
              <td><StatusBadge :value="charge.invoiceStatus" kind="INVOICE_STATUSES" /></td>
            </tr>
          </tbody>
        </table>
      </article>
    </template>

    <template v-else-if="view === 'items'">
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>收费项目与价表</h3>
            <p class="cln-muted">项目编码、医保类别与当前价；调价按生效日期版本化。</p>
          </div>
          <button v-if="canWrite" class="cln-btn small primary" type="button" @click="items.createOpen = true">新增项目</button>
        </header>
        <form class="cln-filter" @submit.prevent="loadItems(1)">
          <label class="cln-field"><span>关键字</span><input v-model="items.keyword" type="search" placeholder="名称 / 编码" /></label>
          <label class="cln-field">
            <span>类别</span>
            <select v-model="items.category">
              <option value="ALL">全部</option>
              <option v-for="item in MEDICAL_ITEM_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field">
            <span>状态</span>
            <select v-model="items.status">
              <option value="ACTIVE">启用</option>
              <option value="INACTIVE">停用</option>
            </select>
          </label>
          <button class="cln-btn small primary" type="submit">查询</button>
        </form>
        <div v-if="items.error" class="cln-alert danger">{{ items.error }}</div>
        <div v-if="items.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!items.items.length" class="cln-empty">暂无收费项目。</div>
        <table v-else class="cln-table">
          <thead><tr><th>编码</th><th>项目</th><th>类别</th><th>规格</th><th class="num">当前价</th><th>医保类别</th><th>状态</th><th>操作</th></tr></thead>
          <tbody>
            <tr v-for="item in items.items" :key="item.itemId">
              <td class="mono">{{ item.itemCode }}</td>
              <td>{{ item.itemName }}</td>
              <td>{{ MEDICAL_ITEM_CATEGORIES.find(c => c.value === item.category)?.label }}</td>
              <td>{{ item.spec || '—' }}</td>
              <td class="num">{{ currency(item.currentPrice) }}</td>
              <td><StatusBadge :value="item.insuranceCategory" kind="INSURANCE_CATEGORIES" /></td>
              <td>{{ item.status }}</td>
              <td><button v-if="canWrite" class="cln-btn tiny" type="button" @click="openPrice(item)">调价</button></td>
            </tr>
          </tbody>
        </table>
        <footer v-if="items.total > items.size" class="cln-pager">
          <button class="cln-btn tiny" type="button" :disabled="items.page <= 1" @click="loadItems(items.page - 1)">上一页</button>
          <span>第 {{ items.page }} 页 / 共 {{ Math.max(1, Math.ceil(items.total / items.size)) }} 页</span>
          <button class="cln-btn tiny" type="button" :disabled="items.page >= Math.ceil(items.total / items.size)" @click="loadItems(items.page + 1)">下一页</button>
        </footer>
      </article>
    </template>

    <template v-else>
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>日结</h3>
            <p class="cln-muted">按收费员与日期汇总现金、电子支付与退费，长短款需登记原因。</p>
          </div>
        </header>
        <form class="cln-filter" @submit.prevent="createDayClose">
          <label class="cln-field"><span>日结日期</span><input v-model="dayClose.closeDate" type="date" /></label>
          <label class="cln-field"><span>收费员标识</span><input v-model="dayClose.cashierId" type="text" placeholder="u_cashier" /></label>
          <button class="cln-btn small primary" type="submit" :disabled="dayClose.submitting">生成日结</button>
        </form>
        <div v-if="dayClose.error" class="cln-alert danger">{{ dayClose.error }}</div>
        <div v-if="dayClose.result" class="cln-receipt">
          <header><span>日结单</span><StatusBadge :value="dayClose.result.status" kind="DAY_CLOSE_STATUSES" /></header>
          <strong class="cln-receipt-no">{{ dayClose.result.closeNo }}</strong>
          <div class="cln-money-grid">
            <div><span>收费笔数</span><strong>{{ dayClose.result.chargeCount }}</strong></div>
            <div><span>合计</span><strong>{{ currency(dayClose.result.totalAmount) }}</strong></div>
            <div><span>现金</span><strong>{{ currency(dayClose.result.cashAmount) }}</strong></div>
            <div><span>电子</span><strong>{{ currency(dayClose.result.electronicAmount) }}</strong></div>
            <div><span>退费</span><strong>{{ currency(dayClose.result.refundAmount) }}</strong></div>
            <div><span>长短款</span><strong>{{ currency(dayClose.result.differenceAmount) }}</strong></div>
          </div>
        </div>
        <div v-if="dayClose.hint" class="cln-alert info" style="margin-top: 12px;">{{ dayClose.hint }}</div>
        <div v-if="dayClose.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!dayClose.list.length" class="cln-empty">暂无日结单。</div>
        <table v-else class="cln-table" style="margin-top: 12px;">
          <thead><tr><th>日结单</th><th>日期</th><th>收费员</th><th class="num">合计</th><th class="num">现金</th><th class="num">电子</th><th>状态</th></tr></thead>
          <tbody>
            <tr v-for="row in dayClose.list" :key="row.dayCloseId">
              <td class="mono">{{ row.closeNo }}</td>
              <td>{{ dateText(row.closeDate) }}</td>
              <td>{{ row.cashierName || row.cashierId }}</td>
              <td class="num">{{ currency(row.totalAmount) }}</td>
              <td class="num">{{ currency(row.cashAmount) }}</td>
              <td class="num">{{ currency(row.electronicAmount) }}</td>
              <td><StatusBadge :value="row.status" kind="DAY_CLOSE_STATUSES" /></td>
            </tr>
          </tbody>
        </table>
      </article>
    </template>

    <div v-if="create.open" class="cln-modal-mask" @click.self="create.open = false">
      <div class="cln-modal wide" role="dialog" aria-label="新建收费单">
        <header class="cln-modal-head">
          <h3>新建收费单</h3>
          <button class="cln-btn tiny" type="button" @click="create.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <div class="cln-form grid-2">
            <label class="cln-field"><span>就诊标识</span><input v-model="create.visitId" type="text" placeholder="vis_xxx" /></label>
            <label class="cln-field"><span>患者标识</span><input v-model="create.patientId" type="text" placeholder="未填就诊时必填" /></label>
          </div>
          <div class="cln-inline" style="margin-top: 8px;">
            <input v-model="create.itemKeyword" class="cln-input-inline" type="search" placeholder="检索收费项目" />
            <button class="cln-btn tiny" type="button" @click="loadCreateItems">检索</button>
          </div>
          <div v-if="create.itemsLoading" class="cln-empty">项目加载中…</div>
          <div v-else class="cln-item-picker">
            <button v-for="item in create.items" :key="item.itemId" class="cln-pick-item" type="button" @click="addCreateLine(item)">
              <strong>{{ item.itemName }}</strong>
              <span>{{ currency(item.currentPrice) }} · {{ item.itemCode }}</span>
            </button>
          </div>
          <h4 class="cln-sub-title">已选明细</h4>
          <div v-if="!create.lines.length" class="cln-empty">尚未选择项目。</div>
          <table v-else class="cln-table compact">
            <thead><tr><th>项目</th><th class="num">单价</th><th class="num">数量</th><th class="num">金额</th><th></th></tr></thead>
            <tbody>
              <tr v-for="(line, index) in create.lines" :key="line.itemId">
                <td>{{ line.itemName }}</td>
                <td class="num">{{ currency(line.unitPrice) }}</td>
                <td class="num"><input v-model.number="line.quantity" class="cln-cell-input" type="number" min="0.01" step="0.01" /></td>
                <td class="num">{{ currency(line.unitPrice * line.quantity) }}</td>
                <td><button class="cln-btn tiny" type="button" @click="create.lines.splice(index, 1)">移除</button></td>
              </tr>
            </tbody>
          </table>
          <div v-if="create.error" class="cln-alert danger" style="margin-top: 10px;">{{ create.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="create.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="create.submitting" @click="submitCreate">创建收费单</button>
        </footer>
      </div>
    </div>

    <div v-if="items.createOpen" class="cln-modal-mask" @click.self="items.createOpen = false">
      <div class="cln-modal" role="dialog" aria-label="新增收费项目">
        <header class="cln-modal-head">
          <h3>新增收费项目</h3>
          <button class="cln-btn tiny" type="button" @click="items.createOpen = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form grid-2">
          <label class="cln-field"><span>项目编码 *</span><input v-model="items.createForm.itemCode" type="text" /></label>
          <label class="cln-field"><span>项目名称 *</span><input v-model="items.createForm.itemName" type="text" /></label>
          <label class="cln-field">
            <span>类别 *</span>
            <select v-model="items.createForm.category">
              <option v-for="item in MEDICAL_ITEM_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field">
            <span>医保类别 *</span>
            <select v-model="items.createForm.insuranceCategory">
              <option v-for="item in INSURANCE_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field"><span>规格</span><input v-model="items.createForm.spec" type="text" /></label>
          <label class="cln-field"><span>单位</span><input v-model="items.createForm.unit" type="text" /></label>
          <label class="cln-field"><span>当前价</span><input v-model.number="items.createForm.currentPrice" type="number" step="0.01" /></label>
          <label class="cln-field"><span>税率</span><input v-model.number="items.createForm.taxRate" type="number" step="0.01" /></label>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="items.createOpen = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="items.submitting" @click="submitItem">保存项目</button>
        </footer>
      </div>
    </div>

    <div v-if="items.priceOpen" class="cln-modal-mask" @click.self="items.priceOpen = false">
      <div class="cln-modal" role="dialog" aria-label="调价">
        <header class="cln-modal-head">
          <h3>调价 · {{ items.priceTarget?.itemName }}</h3>
          <button class="cln-btn tiny" type="button" @click="items.priceOpen = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form">
          <label class="cln-field"><span>新价格 *</span><input v-model.number="items.priceForm.price" type="number" step="0.01" /></label>
          <label class="cln-field"><span>生效日期 *</span><input v-model="items.priceForm.effectiveFrom" type="date" /></label>
          <p class="cln-muted">当前价 {{ currency(items.priceTarget?.currentPrice) }}，调价后按生效日期生成新版本。</p>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="items.priceOpen = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="items.submitting" @click="submitPrice">确认调价</button>
        </footer>
      </div>
    </div>

    <div v-if="refundDialog.open" class="cln-modal-mask" @click.self="refundDialog.open = false">
      <div class="cln-modal" role="dialog" aria-label="发起退费">
        <header class="cln-modal-head">
          <h3>发起退费</h3>
          <button class="cln-btn tiny" type="button" @click="refundDialog.open = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form">
          <label class="cln-field"><span>退费金额 *</span><input v-model="refundDialog.amount" type="number" step="0.01" /></label>
          <label class="cln-field">
            <span>退费方式</span>
            <select v-model="refundDialog.refundMethod">
              <option value="ORIGINAL">原路退回</option>
              <option value="CASH">现金</option>
            </select>
          </label>
          <label class="cln-field"><span>退费原因 *</span><input v-model="refundDialog.reason" type="text" maxlength="200" /></label>
          <div v-if="refundDialog.error" class="cln-alert danger">{{ refundDialog.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="refundDialog.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="refundDialog.submitting" @click="submitRefund">提交退费</button>
        </footer>
      </div>
    </div>

    <div v-if="cancelDialog.open" class="cln-modal-mask" @click.self="cancelDialog.open = false">
      <div class="cln-modal" role="dialog" aria-label="作废收费单">
        <header class="cln-modal-head">
          <h3>作废收费单</h3>
          <button class="cln-btn tiny" type="button" @click="cancelDialog.open = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form">
          <label class="cln-field"><span>作废原因 *</span><input v-model="cancelDialog.reason" type="text" maxlength="200" /></label>
          <div v-if="cancelDialog.error" class="cln-alert danger">{{ cancelDialog.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="cancelDialog.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="cancelDialog.submitting" @click="submitCancelCharge">确认作废</button>
        </footer>
      </div>
    </div>
  </section>
</template>
