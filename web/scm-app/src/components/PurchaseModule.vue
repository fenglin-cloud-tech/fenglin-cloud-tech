<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import RequisitionListView from './purchase/RequisitionListView.vue'
import RequisitionFormDialog from './purchase/RequisitionFormDialog.vue'
import RfqView from './purchase/RfqView.vue'
import PurchaseOrderListView from './purchase/PurchaseOrderListView.vue'
import PurchaseOrderDetail from './purchase/PurchaseOrderDetail.vue'
import PurchaseOrderFormDialog from './purchase/PurchaseOrderFormDialog.vue'
import ReceiptView from './purchase/ReceiptView.vue'
import ReceiptDialog from './purchase/ReceiptDialog.vue'
import PriceLibraryView from './purchase/PriceLibraryView.vue'
import ApprovalDialog from './purchase/ApprovalDialog.vue'
import { SCM_PERMISSIONS } from '../constants'
import { missingPermissionNotes } from '../permissions'
import { currency } from '../format'

const props = defineProps({
  sub: { type: String, default: 'requisitions' },
  meta: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['sub-change'])

const ctx = inject('scm')
const client = ctx.client
const permissionSet = computed(() => ctx.permissionSet.value)

const filters = reactive({ keyword: '', status: 'ALL', priority: 'ALL' })

const requisitions = reactive({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null })

const rfqs = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  filters: { keyword: '', status: 'ALL' },
  selected: null,
  selectedLoading: false,
  selectedError: '',
  busy: false
})

const orders = reactive({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null })
const orderDetail = reactive({ id: '', data: null, loading: false, error: '' })

const receipts = reactive({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, pendingOrders: [], filters: { keyword: '', type: 'ALL' } })

const prices = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 20,
  loading: false,
  error: '',
  keyword: '',
  history: { materialId: '', items: [] },
  historyLoading: false
})

const lookups = reactive({
  materials: [],
  suppliers: [],
  warehouses: [],
  requisitions: [],
  loaded: false
})

const dialogs = reactive({
  requisition: { open: false, prefill: null },
  approval: { open: false, kind: '', record: null },
  order: { open: false, prefill: null },
  receipt: { open: false, order: null, mode: 'receipt' }
})

const convertingRequisitionId = ref('')

const permissionNotes = computed(() => {
  const list = [
    SCM_PERMISSIONS.PURCHASE_WRITE,
    SCM_PERMISSIONS.PURCHASE_APPROVE,
    SCM_PERMISSIONS.PURCHASE_RECEIVE,
    SCM_PERMISSIONS.PURCHASE_PRICE
  ]
  return missingPermissionNotes(permissionSet.value, list)
})

async function loadLookups() {
  if (lookups.loaded) {
    return
  }
  try {
    const [materials, suppliers, warehouses, requisitions] = await Promise.all([
      client.value.materials({ page: 1, size: 100 }),
      client.value.suppliers({ page: 1, size: 100 }),
      client.value.warehouses(),
      client.value.requisitions({ status: 'APPROVED', page: 1, size: 50 })
    ])
    lookups.materials = materials.items || []
    lookups.suppliers = suppliers.items || []
    lookups.warehouses = warehouses || []
    lookups.requisitions = requisitions.items || []
    lookups.loaded = true
  } catch (e) {
    ctx.showToast(e.message || '采购基础数据加载失败')
  }
}

async function loadRequisitions(page = requisitions.page) {
  requisitions.loading = true
  requisitions.error = ''
  try {
    const data = await client.value.requisitions({
      keyword: filters.keyword,
      status: filters.status,
      priority: filters.priority,
      page,
      size: requisitions.size
    })
    requisitions.items = data.items || []
    requisitions.total = data.total || 0
    requisitions.page = data.page || page
    requisitions.summary = data.summary || null
  } catch (e) {
    requisitions.error = e.message || '请购单加载失败'
  } finally {
    requisitions.loading = false
  }
}

async function loadRfqs(page = rfqs.page) {
  rfqs.loading = true
  rfqs.error = ''
  try {
    const data = await client.value.rfqs({ ...rfqs.filters, page, size: rfqs.size })
    rfqs.items = data.items || []
    rfqs.total = data.total || 0
    rfqs.page = data.page || page
    const targetId = rfqs.selected?.id || rfqs.items[0]?.id
    if (targetId) {
      await loadRfqDetail(targetId)
    }
  } catch (e) {
    rfqs.error = e.message || '询价单加载失败'
  } finally {
    rfqs.loading = false
  }
}

async function loadRfqDetail(id) {
  rfqs.selectedLoading = true
  rfqs.selectedError = ''
  try {
    rfqs.selected = await client.value.rfq(id)
  } catch (e) {
    rfqs.selected = null
    rfqs.selectedError = e.message || '询价明细加载失败'
  } finally {
    rfqs.selectedLoading = false
  }
}

async function loadOrders(page = orders.page) {
  orders.loading = true
  orders.error = ''
  try {
    const data = await client.value.purchaseOrders({
      keyword: filters.keyword,
      status: filters.status,
      page,
      size: orders.size
    })
    orders.items = data.items || []
    orders.total = data.total || 0
    orders.page = data.page || page
    orders.summary = data.summary || null
  } catch (e) {
    orders.error = e.message || '采购订单加载失败'
  } finally {
    orders.loading = false
  }
}

async function loadOrderDetail(id) {
  orderDetail.id = id
  orderDetail.loading = true
  orderDetail.error = ''
  try {
    orderDetail.data = await client.value.purchaseOrder(id)
  } catch (e) {
    orderDetail.data = null
    orderDetail.error = e.message || '采购订单详情加载失败'
  } finally {
    orderDetail.loading = false
  }
}

async function loadReceipts(page = receipts.page) {
  receipts.loading = true
  receipts.error = ''
  try {
    const [data, pending] = await Promise.all([
      client.value.receipts({ ...receipts.filters, page, size: receipts.size }),
      client.value.purchaseOrders({ status: 'APPROVED', page: 1, size: 50 })
    ])
    const partial = await client.value.purchaseOrders({ status: 'PARTIAL_RECEIVED', page: 1, size: 50 })
    receipts.items = data.items || []
    receipts.total = data.total || 0
    receipts.page = data.page || page
    receipts.summary = data.summary || null
    receipts.pendingOrders = [...(pending.items || []), ...(partial.items || [])]
  } catch (e) {
    receipts.error = e.message || '收货记录加载失败'
  } finally {
    receipts.loading = false
  }
}

async function loadPrices(page = prices.page) {
  prices.loading = true
  prices.error = ''
  try {
    const data = await client.value.priceLibrary({ keyword: prices.keyword, page, size: prices.size })
    prices.items = data.items || []
    prices.total = data.total || 0
    prices.page = data.page || page
    const target = prices.history.materialId || prices.items[0]?.materialId
    if (target) {
      await loadPriceHistory(target)
    }
  } catch (e) {
    prices.error = e.message || '价格库加载失败'
  } finally {
    prices.loading = false
  }
}

async function loadPriceHistory(materialId) {
  prices.historyLoading = true
  prices.history = { materialId, items: [] }
  try {
    prices.history = await client.value.priceHistory(materialId)
  } catch (e) {
    ctx.showToast(e.message || '历史价加载失败')
  } finally {
    prices.historyLoading = false
  }
}

async function loadCurrent() {
  await loadLookups()
  if (orderDetail.id) {
    loadOrderDetail(orderDetail.id)
    return
  }
  if (props.sub === 'requisitions') {
    loadRequisitions(1)
  } else if (props.sub === 'rfq') {
    loadRfqs(1)
  } else if (props.sub === 'orders') {
    loadOrders(1)
  } else if (props.sub === 'receipts') {
    loadReceipts(1)
  } else if (props.sub === 'prices') {
    loadPrices(1)
  }
}

function searchRequisitions(next) {
  Object.assign(filters, next)
  loadRequisitions(1)
}

function resetRequisitions() {
  filters.keyword = ''
  filters.status = 'ALL'
  filters.priority = 'ALL'
  loadRequisitions(1)
}

function closeOrderDetail() {
  orderDetail.id = ''
  orderDetail.data = null
  orderDetail.error = ''
  loadOrders(orders.page)
}

function openRequisitionForm() {
  dialogs.requisition.prefill = null
  dialogs.requisition.open = true
}

async function createRequisition(payload) {
  return client.value.createRequisition({
    ...payload,
    requester: payload.requester || ctx.userName
  })
}

async function onRequisitionCreated(saved) {
  dialogs.requisition.open = false
  ctx.showToast(`请购单 ${saved?.no || ''} 已保存为草稿`)
  await loadRequisitions(1)
}

async function submitRequisition(item) {
  try {
    await client.value.submitRequisition(item.id)
    ctx.showToast(`请购单 ${item.no} 已提交审批`)
    await loadRequisitions(requisitions.page)
  } catch (e) {
    ctx.showToast(e.message || '提交审批失败')
  }
}

function openRequisitionApproval(item) {
  dialogs.approval.kind = 'requisition'
  dialogs.approval.record = item
  dialogs.approval.open = true
}

function openOrderApproval(item) {
  dialogs.approval.kind = 'order'
  dialogs.approval.record = item
  dialogs.approval.open = true
}

const approvalSummary = computed(() => {
  const record = dialogs.approval.record
  if (!record) {
    return []
  }
  if (dialogs.approval.kind === 'requisition') {
    return [
      { label: '请购单号', value: record.no },
      { label: '申请部门', value: record.department },
      { label: '申请人', value: record.requester },
      { label: '预算金额', value: currency(record.budget), numeric: true },
      { label: '需求日期', value: record.needByDate || '—' },
      { label: '用途', value: record.purpose || '—' }
    ]
  }
  return [
    { label: '采购订单', value: record.no },
    { label: '供应商', value: record.supplierName },
    { label: '含税金额', value: currency(record.amountWithTax), numeric: true },
    { label: '采购员', value: record.buyer },
    { label: '交期', value: record.expectedDate || '—' },
    { label: '收货仓', value: record.warehouseName || '—' }
  ]
})

async function submitApproval(body) {
  const record = dialogs.approval.record
  if (dialogs.approval.kind === 'requisition') {
    return client.value.approveRequisition(record.id, body)
  }
  return client.value.approvePurchaseOrder(record.id, body)
}

async function loadApprovedRequisitions() {
  try {
    const result = await client.value.requisitions({ status: 'APPROVED', page: 1, size: 50 })
    lookups.requisitions = result.items || []
  } catch {
    lookups.requisitions = []
  }
}

async function onApproved() {
  const kind = dialogs.approval.kind
  dialogs.approval.open = false
  ctx.showToast(kind === 'requisition' ? '请购审批结果已保存' : '采购订单审批结果已保存')
  if (kind === 'requisition') {
    await loadRequisitions(requisitions.page)
    await loadApprovedRequisitions()
  } else {
    await loadOrders(orders.page)
    if (orderDetail.id) {
      loadOrderDetail(orderDetail.id)
    }
  }
}

function convertRequisition(item) {
  convertingRequisitionId.value = item.id
  dialogs.order.prefill = {
    supplierId: '',
    department: item.department,
    buyer: item.requester,
    sourceRequisitionNo: item.no,
    remark: item.purpose,
    lines: (item.lines || []).map(line => ({
      materialId: line.materialId,
      quantity: line.quantity,
      estimatedPrice: line.estimatedPrice,
      priceSource: '请购估算价'
    }))
  }
  dialogs.order.open = true
  emit('sub-change', 'orders')
}

function openOrderForm() {
  convertingRequisitionId.value = ''
  dialogs.order.prefill = null
  dialogs.order.open = true
}

async function createOrder(payload) {
  return client.value.createPurchaseOrder({
    ...payload,
    buyer: payload.buyer || ctx.userName
  })
}

async function onOrderCreated(saved) {
  dialogs.order.open = false
  ctx.showToast(`采购订单 ${saved?.no || ''} 已保存为草稿`)
  if (convertingRequisitionId.value) {
    await client.value.convertRequisition(convertingRequisitionId.value).catch(() => null)
    convertingRequisitionId.value = ''
  }
  await loadOrders(1)
  if (saved?.id) {
    loadOrderDetail(saved.id)
  }
}

async function submitOrder(item) {
  try {
    await client.value.submitPurchaseOrder(item.id)
    ctx.showToast(`采购订单 ${item.no} 已提交审批`)
    await loadOrders(orders.page)
    if (orderDetail.id === item.id) {
      loadOrderDetail(item.id)
    }
  } catch (e) {
    ctx.showToast(e.message || '提交审批失败')
  }
}

function openReceipt(order, mode) {
  dialogs.receipt.order = order
  dialogs.receipt.mode = mode
  dialogs.receipt.open = true
}

async function submitReceipt(body) {
  const order = dialogs.receipt.order
  if (dialogs.receipt.mode === 'return') {
    return client.value.returnPurchaseOrder(order.id, body)
  }
  return client.value.receivePurchaseOrder(order.id, body)
}

async function onReceiptSubmitted(saved) {
  const mode = dialogs.receipt.mode
  dialogs.receipt.open = false
  ctx.showToast(mode === 'return' ? '采购退货已登记，库存已扣减' : '采购收货已入库，移动加权成本已更新')
  if (orderDetail.id) {
    loadOrderDetail(orderDetail.id)
  }
  await loadOrders(orders.page)
  if (props.sub === 'receipts') {
    await loadReceipts(1)
  }
  return saved
}

async function onCreateRfq(payload) {
  rfqs.busy = true
  try {
    const created = await client.value.createRfq({ ...payload, buyer: ctx.userName })
    ctx.showToast(`询价单 ${created.no} 已创建`)
    await loadRfqs(1)
    if (created.id) {
      await loadRfqDetail(created.id)
    }
  } catch (e) {
    ctx.showToast(e.message || '询价单创建失败')
  } finally {
    rfqs.busy = false
  }
}

async function onAddQuote(id, payload) {
  rfqs.busy = true
  try {
    await client.value.addRfqQuote(id, payload)
    ctx.showToast('供应商报价已登记')
    await loadRfqs(rfqs.page)
    await loadRfqDetail(id)
  } catch (e) {
    ctx.showToast(e.message || '报价登记失败')
  } finally {
    rfqs.busy = false
  }
}

async function onCompareRfq(rfq) {
  try {
    await client.value.compareRfq(rfq.id)
    ctx.showToast('询价单已进入比价中')
    await loadRfqs(rfqs.page)
    await loadRfqDetail(rfq.id)
  } catch (e) {
    ctx.showToast(e.message || '发起比价失败')
  }
}

async function onAwardRfq(id, payload) {
  rfqs.busy = true
  try {
    await client.value.awardRfq(id, payload)
    ctx.showToast('询价定标完成，已记录定标理由')
    await loadRfqs(rfqs.page)
    await loadRfqDetail(id)
  } catch (e) {
    ctx.showToast(e.message || '定标失败')
  } finally {
    rfqs.busy = false
  }
}

watch(() => props.sub, value => {
  if (value !== 'orders') {
    orderDetail.id = ''
    orderDetail.data = null
  }
  if (value === 'requisitions') {
    loadRequisitions(requisitions.page)
  } else if (value === 'rfq') {
    loadRfqs(rfqs.page)
  } else if (value === 'orders') {
    loadOrders(orders.page)
  } else if (value === 'receipts') {
    loadReceipts(1)
  } else if (value === 'prices') {
    loadPrices(1)
  }
})

onMounted(loadCurrent)

defineExpose({ loadRequisitions, loadOrders })
</script>

<template>
  <section class="scm-module">
    <PurchaseOrderDetail
      v-if="sub === 'orders' && orderDetail.id"
      :order="orderDetail.data"
      :loading="orderDetail.loading"
      :error="orderDetail.error"
      :permission-set="permissionSet"
      @back="closeOrderDetail"
      @retry="loadOrderDetail(orderDetail.id)"
      @submit="submitOrder(orderDetail.data || {})"
      @approve="openOrderApproval(orderDetail.data || {})"
      @receive="openReceipt(orderDetail.data, 'receipt')"
      @return="openReceipt(orderDetail.data, 'return')"
    />

    <RequisitionListView
      v-else-if="sub === 'requisitions'"
      :items="requisitions.items"
      :total="requisitions.total"
      :page="requisitions.page"
      :size="requisitions.size"
      :loading="requisitions.loading"
      :error="requisitions.error"
      :summary="requisitions.summary"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="searchRequisitions"
      @reset="resetRequisitions"
      @page-change="page => loadRequisitions(page)"
      @size-change="size => { requisitions.size = size; loadRequisitions(1) }"
      @create="openRequisitionForm"
      @submit="submitRequisition"
      @approve="openRequisitionApproval"
      @convert="convertRequisition"
      @retry="loadRequisitions(requisitions.page)"
    />

    <RfqView
      v-else-if="sub === 'rfq'"
      :items="rfqs.items"
      :total="rfqs.total"
      :page="rfqs.page"
      :size="rfqs.size"
      :loading="rfqs.loading"
      :error="rfqs.error"
      :selected="rfqs.selected"
      :selected-loading="rfqs.selectedLoading"
      :selected-error="rfqs.selectedError"
      :suppliers="lookups.suppliers"
      :requisitions="lookups.requisitions"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      :busy="rfqs.busy"
      @search="value => { rfqs.filters = { ...value }; loadRfqs(1) }"
      @reset="rfqs.filters = { keyword: '', status: 'ALL' }; loadRfqs(1)"
      @page-change="page => loadRfqs(page)"
      @select="loadRfqDetail"
      @create="onCreateRfq"
      @add-quote="onAddQuote"
      @compare="onCompareRfq"
      @award="onAwardRfq"
      @retry="loadRfqs(rfqs.page)"
      @retry-detail="rfqs.selected && loadRfqDetail(rfqs.selected.id)"
    />

    <PurchaseOrderListView
      v-else-if="sub === 'orders'"
      :items="orders.items"
      :total="orders.total"
      :page="orders.page"
      :size="orders.size"
      :loading="orders.loading"
      :error="orders.error"
      :summary="orders.summary"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(filters, value); loadOrders(1) }"
      @reset="filters.keyword = ''; filters.status = 'ALL'; loadOrders(1)"
      @page-change="page => loadOrders(page)"
      @size-change="size => { orders.size = size; loadOrders(1) }"
      @create="openOrderForm"
      @view="loadOrderDetail"
      @submit="submitOrder"
      @approve="openOrderApproval"
      @retry="loadOrders(orders.page)"
    />

    <ReceiptView
      v-else-if="sub === 'receipts'"
      :items="receipts.items"
      :total="receipts.total"
      :page="receipts.page"
      :size="receipts.size"
      :loading="receipts.loading"
      :error="receipts.error"
      :summary="receipts.summary"
      :pending-orders="receipts.pendingOrders"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { receipts.filters = { ...value }; loadReceipts(1) }"
      @page-change="page => loadReceipts(page)"
      @size-change="size => { receipts.size = size; loadReceipts(1) }"
      @receive="order => openReceipt(order, 'receipt')"
      @return="order => openReceipt(order, 'return')"
      @view-order="id => { emit('sub-change', 'orders'); loadOrderDetail(id) }"
      @retry="loadReceipts(receipts.page)"
    />

    <PriceLibraryView
      v-else
      :items="prices.items"
      :total="prices.total"
      :page="prices.page"
      :size="prices.size"
      :loading="prices.loading"
      :error="prices.error"
      :history="prices.history"
      :history-loading="prices.historyLoading"
      @search="value => { prices.keyword = value.keyword; loadPrices(1) }"
      @page-change="page => loadPrices(page)"
      @select-history="loadPriceHistory"
      @retry="loadPrices(prices.page)"
    />

    <RequisitionFormDialog
      v-if="dialogs.requisition.open"
      :materials="lookups.materials"
      :departments="meta.departments || []"
      :submit-handler="createRequisition"
      :prefill="dialogs.requisition.prefill"
      @close="dialogs.requisition.open = false"
      @submitted="onRequisitionCreated"
    />

    <ApprovalDialog
      v-if="dialogs.approval.open && dialogs.approval.record"
      :title="dialogs.approval.kind === 'requisition' ? '请购单审批' : '采购订单审批'"
      :description="dialogs.approval.kind === 'requisition'
        ? '核对预算、需求日期与请购明细，批准后可转采购订单。'
        : '核对供应商状态、价格来源、交付计划与预算，批准后可办理收货。'"
      :summary="approvalSummary"
      :submit-handler="submitApproval"
      @close="dialogs.approval.open = false"
      @submitted="onApproved"
    />

    <PurchaseOrderFormDialog
      v-if="dialogs.order.open"
      :suppliers="lookups.suppliers"
      :materials="lookups.materials"
      :warehouses="lookups.warehouses"
      :departments="meta.departments || []"
      :submit-handler="createOrder"
      :prefill="dialogs.order.prefill"
      @close="dialogs.order.open = false"
      @submitted="onOrderCreated"
    />

    <ReceiptDialog
      v-if="dialogs.receipt.open && dialogs.receipt.order"
      :order="dialogs.receipt.order"
      :warehouses="lookups.warehouses"
      :mode="dialogs.receipt.mode"
      :submit-handler="submitReceipt"
      @close="dialogs.receipt.open = false"
      @submitted="onReceiptSubmitted"
    />
  </section>
</template>
