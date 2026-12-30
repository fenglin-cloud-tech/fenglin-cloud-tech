<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import OrderListView from './OrderListView.vue'
import OrderDetail from './OrderDetail.vue'
import OrderFormDialog from './OrderFormDialog.vue'
import OrderConvertDialog from './OrderConvertDialog.vue'
import ShipmentDialog from './ShipmentDialog.vue'
import ReturnDialog from './ReturnDialog.vue'
import PaymentDialog from './PaymentDialog.vue'
import InvoiceLinkDialog from './InvoiceLinkDialog.vue'
import FulfillmentView from './FulfillmentView.vue'
import DrawerShell from '../DrawerShell.vue'
import { CRM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, orderActionStates } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'orders' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('crm')

const filters = reactive({ keyword: '', status: 'ALL', paymentStatus: 'ALL' })
const page = ref(1)
const size = ref(10)
const orders = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const detail = reactive({ open: false, loading: false, error: '', order: null })

const form = reactive({ open: false, submitting: false, error: '' })
const convert = reactive({ open: false, submitting: false, error: '' })
const shipment = reactive({ open: false, submitting: false, error: '' })
const returnState = reactive({ open: false, submitting: false, error: '' })
const payment = reactive({ open: false, submitting: false, error: '' })
const invoice = reactive({ open: false, loading: false, submitting: false, error: '', candidates: [] })

const accounts = ref([])
const quotes = ref([])
const contracts = ref([])
let optionsLoaded = false

const createAction = computed(() => orderActionStates(null, { permissionSet: props.permissionSet }))
const detailActions = computed(() => orderActionStates(detail.order || {}, { permissionSet: props.permissionSet }))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.ORDER_WRITE
]))

async function loadOrders() {
  orders.loading = true
  orders.error = ''
  try {
    const params = props.sub === 'fulfillment'
      ? { page: 1, size: 100, status: 'ALL', paymentStatus: 'ALL', keyword: '' }
      : { ...filters, page: page.value, size: size.value }
    const data = await client.value.orders(params)
    orders.items = data.items || []
    orders.total = data.total || 0
    orders.summary = data.summary || null
  } catch (error) {
    orders.error = error.message
    orders.items = []
  } finally {
    orders.loading = false
  }
}

async function loadOptions() {
  if (optionsLoaded) {
    return
  }
  optionsLoaded = true
  try {
    const [accountPage, quotePage, contractPage] = await Promise.all([
      client.value.accounts({ page: 1, size: 100 }),
      client.value.quotes({ page: 1, size: 100 }),
      client.value.contracts({ page: 1, size: 100 })
    ])
    accounts.value = accountPage.items || []
    quotes.value = quotePage.items || []
    contracts.value = contractPage.items || []
  } catch {
    accounts.value = []
    quotes.value = []
    contracts.value = []
    optionsLoaded = false
  }
}

async function openDetail(item) {
  detail.open = true
  detail.loading = true
  detail.error = ''
  detail.order = item
  try {
    detail.order = await client.value.order(item.id)
  } catch (error) {
    detail.error = error.message
  } finally {
    detail.loading = false
  }
}

function openCreate() {
  form.error = ''
  form.open = true
  loadOptions()
}

function openConvert() {
  convert.error = ''
  convert.open = true
  loadOptions()
}

async function submitCreate(body) {
  form.submitting = true
  form.error = ''
  try {
    const created = await client.value.createOrder(body)
    form.open = false
    showToast(`订单 ${created.no} 已创建`)
    await loadOrders()
    await openDetail(created)
  } catch (error) {
    form.error = error.message
  } finally {
    form.submitting = false
  }
}

async function submitConvert(body) {
  convert.submitting = true
  convert.error = ''
  try {
    const created = body.source === 'QUOTE'
      ? await client.value.createOrderFromQuote(body)
      : await client.value.createOrderFromContract(body)
    convert.open = false
    showToast(`订单 ${created.no} 已转入，状态：待确认`)
    await loadOrders()
    await openDetail(created)
  } catch (error) {
    convert.error = error.message
  } finally {
    convert.submitting = false
  }
}

async function confirmOrder() {
  try {
    detail.order = await client.value.confirmOrder(detail.order.id)
    showToast('订单已确认，可登记发货')
    await loadOrders()
  } catch (error) {
    showToast(`确认失败：${error.message}`)
  }
}

async function allocateOrder() {
  try {
    detail.order = await client.value.allocateOrder(detail.order.id, {
      warehouseId: 'WH-MAIN',
      warehouseName: '主仓'
    })
    showToast('库存已分配（主仓），可登记发货')
    await loadOrders()
  } catch (error) {
    showToast(`分配失败：${error.message}`)
  }
}

function openShipment() {
  shipment.error = ''
  shipment.open = true
}

async function submitShipment(body) {
  shipment.submitting = true
  shipment.error = ''
  try {
    detail.order = await client.value.shipOrder(detail.order.id, body)
    shipment.open = false
    showToast('发货已登记，订单状态更新为已发货')
    await loadOrders()
  } catch (error) {
    shipment.error = error.message
  } finally {
    shipment.submitting = false
  }
}

async function receiveOrder() {
  try {
    detail.order = await client.value.receiveOrder(detail.order.id, {
      receiver: detail.order.contactName
    })
    showToast('订单已签收')
    await loadOrders()
  } catch (error) {
    showToast(`签收失败：${error.message}`)
  }
}

function openReturn() {
  returnState.error = ''
  returnState.open = true
}

async function submitReturn(body) {
  returnState.submitting = true
  returnState.error = ''
  try {
    detail.order = await client.value.returnOrder(detail.order.id, { ...body, order: detail.order })
    returnState.open = false
    showToast('退货已登记，退货记录已写入订单')
    await loadOrders()
  } catch (error) {
    returnState.error = error.message
  } finally {
    returnState.submitting = false
  }
}

function openPayment() {
  payment.error = ''
  payment.open = true
}

async function submitPayment(body) {
  payment.submitting = true
  payment.error = ''
  try {
    detail.order = await client.value.registerOrderPayment(detail.order.id, body)
    payment.open = false
    showToast('回款已登记，回款状态已更新')
    await loadOrders()
  } catch (error) {
    payment.error = error.message
  } finally {
    payment.submitting = false
  }
}

async function openInvoice() {
  invoice.open = true
  invoice.loading = true
  invoice.error = ''
  invoice.candidates = []
  try {
    invoice.candidates = await client.value.orderInvoiceCandidates(detail.order.id)
  } catch (error) {
    invoice.error = error.message
  } finally {
    invoice.loading = false
  }
}

async function submitInvoice(payload) {
  invoice.submitting = true
  invoice.error = ''
  try {
    detail.order = await client.value.linkOrderInvoices(detail.order.id, payload)
    invoice.open = false
    showToast(`发票 ${payload.invoiceNo} 已关联，已开票金额按发票汇总`)
    await loadOrders()
  } catch (error) {
    invoice.error = error.message
  } finally {
    invoice.submitting = false
  }
}

function search(values) {
  Object.assign(filters, values)
  page.value = 1
  loadOrders()
}

function reset() {
  Object.assign(filters, { keyword: '', status: 'ALL', paymentStatus: 'ALL' })
  page.value = 1
  loadOrders()
}

function changePage(value) {
  page.value = value
  loadOrders()
}

function changeSize(value) {
  size.value = value
  page.value = 1
  loadOrders()
}

watch(() => props.sub, () => {
  page.value = 1
  loadOrders()
})

onMounted(loadOrders)
</script>

<template>
  <div>
    <OrderListView
      v-if="sub === 'orders'"
      :items="orders.items"
      :total="orders.total"
      :page="page"
      :size="size"
      :loading="orders.loading"
      :error="orders.error"
      :filters="filters"
      :summary="orders.summary"
      :actions="createAction"
      :permission-notes="permissionNotes"
      @search="search"
      @reset="reset"
      @page-change="changePage"
      @size-change="changeSize"
      @view="openDetail"
      @create="openCreate"
      @convert="openConvert"
      @retry="loadOrders"
    />

    <FulfillmentView
      v-else
      :items="orders.items"
      :summary="orders.summary"
      :loading="orders.loading"
      :error="orders.error"
      @retry="loadOrders"
      @view="openDetail"
    />

    <DrawerShell
      v-if="detail.open"
      :title="detail.order?.no || '订单详情'"
      :subtitle="`${detail.order?.name || ''} · ${detail.order?.accountName || ''}`"
      wide
      @close="detail.open = false"
    >
      <OrderDetail
        :order="detail.order"
        :loading="detail.loading"
        :error="detail.error"
        :actions="detailActions"
        @retry="detail.order && openDetail(detail.order)"
        @confirm="confirmOrder"
        @allocate="allocateOrder"
        @ship="openShipment"
        @receive="receiveOrder"
        @return="openReturn"
        @payment="openPayment"
        @invoice="openInvoice"
      />
    </DrawerShell>

    <OrderFormDialog
      v-if="form.open"
      :accounts="accounts"
      :submitting="form.submitting"
      :error="form.error"
      @close="form.open = false"
      @submit="submitCreate"
    />

    <OrderConvertDialog
      v-if="convert.open"
      :quotes="quotes"
      :contracts="contracts"
      :submitting="convert.submitting"
      :error="convert.error"
      @close="convert.open = false"
      @submit="submitConvert"
    />

    <ShipmentDialog
      v-if="shipment.open"
      :order="detail.order"
      :submitting="shipment.submitting"
      :error="shipment.error"
      @close="shipment.open = false"
      @submit="submitShipment"
    />

    <ReturnDialog
      v-if="returnState.open"
      :order="detail.order"
      :submitting="returnState.submitting"
      :error="returnState.error"
      @close="returnState.open = false"
      @submit="submitReturn"
    />

    <InvoiceLinkDialog
      v-if="invoice.open"
      :order="detail.order"
      :candidates="invoice.candidates"
      :submitting="invoice.submitting"
      :error="invoice.error"
      @close="invoice.open = false"
      @submit="submitInvoice"
    />

    <PaymentDialog
      v-if="payment.open"
      :order="detail.order"
      :submitting="payment.submitting"
      :error="payment.error"
      @close="payment.open = false"
      @submit="submitPayment"
    />
  </div>
</template>
