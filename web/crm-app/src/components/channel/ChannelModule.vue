<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import DealerListView from './DealerListView.vue'
import DealerDetail from './DealerDetail.vue'
import DealerFormDialog from './DealerFormDialog.vue'
import DealerApproveDialog from './DealerApproveDialog.vue'
import PolicyView from './PolicyView.vue'
import RebateView from './RebateView.vue'
import ChannelOrderView from './ChannelOrderView.vue'
import ChannelInventoryView from './ChannelInventoryView.vue'
import ChannelPortalView from './ChannelPortalView.vue'
import DrawerShell from '../DrawerShell.vue'
import { CRM_PERMISSIONS } from '../../constants'
import { channelActionStates, missingPermissionNotes } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'dealers' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('crm')

const filters = reactive({ keyword: '', status: 'ALL', level: 'ALL' })
const orderFilters = reactive({ keyword: '', status: 'ALL' })
const page = ref(1)
const size = ref(10)
const orderPage = ref(1)
const orderSize = ref(10)

const dealers = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const policyState = reactive({ policies: [], rules: [], loading: false, error: '' })
const rebateState = reactive({ items: [], summary: null, rules: [], loading: false, error: '' })
const orderState = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const inventoryState = reactive({ items: [], summary: null, loading: false, error: '' })
const portalState = reactive({ data: null, loading: false, error: '' })

const detail = reactive({ open: false, loading: false, error: '', dealer: null })
const form = reactive({ open: false, submitting: false, error: '' })
const approve = reactive({ open: false, submitting: false, error: '', dealer: null })

const createAction = computed(() => channelActionStates(null, { permissionSet: props.permissionSet }))
const detailActions = computed(() => channelActionStates(detail.dealer || {}, { permissionSet: props.permissionSet }))
const settleAction = computed(() => channelActionStates(null, { permissionSet: props.permissionSet }).settle)
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.CHANNEL_WRITE,
  CRM_PERMISSIONS.CHANNEL_APPROVE,
  CRM_PERMISSIONS.CHANNEL_SETTLE
]))

async function loadDealers() {
  dealers.loading = true
  dealers.error = ''
  try {
    const data = await client.value.dealers({ ...filters, page: page.value, size: size.value })
    dealers.items = data.items || []
    dealers.total = data.total || 0
    dealers.summary = data.summary || null
  } catch (error) {
    dealers.error = error.message
    dealers.items = []
  } finally {
    dealers.loading = false
  }
}

async function loadPolicies() {
  policyState.loading = true
  policyState.error = ''
  try {
    const [policies, rules] = await Promise.all([
      client.value.channelPolicies(),
      client.value.rebateRules()
    ])
    policyState.policies = policies || []
    policyState.rules = rules || []
  } catch (error) {
    policyState.error = error.message
  } finally {
    policyState.loading = false
  }
}

async function loadRebates() {
  rebateState.loading = true
  rebateState.error = ''
  try {
    const data = await client.value.rebateStatements({ page: 1, size: 50 })
    rebateState.items = data.items || []
    rebateState.summary = data.summary || null
    rebateState.rules = data.rules || []
  } catch (error) {
    rebateState.error = error.message
    rebateState.items = []
  } finally {
    rebateState.loading = false
  }
}

async function loadOrders() {
  orderState.loading = true
  orderState.error = ''
  try {
    const data = await client.value.channelOrders({ ...orderFilters, page: orderPage.value, size: orderSize.value })
    orderState.items = data.items || []
    orderState.total = data.total || 0
    orderState.summary = data.summary || null
  } catch (error) {
    orderState.error = error.message
    orderState.items = []
  } finally {
    orderState.loading = false
  }
}

async function loadInventory() {
  inventoryState.loading = true
  inventoryState.error = ''
  try {
    const data = await client.value.channelInventory({ page: 1, size: 50 })
    inventoryState.items = data.items || []
    inventoryState.summary = data.summary || null
  } catch (error) {
    inventoryState.error = error.message
    inventoryState.items = []
  } finally {
    inventoryState.loading = false
  }
}

async function loadPortal() {
  portalState.loading = true
  portalState.error = ''
  try {
    portalState.data = await client.value.channelPortal()
  } catch (error) {
    portalState.error = error.message
    portalState.data = null
  } finally {
    portalState.loading = false
  }
}

function loadCurrent() {
  if (props.sub === 'policies') {
    return loadPolicies()
  }
  if (props.sub === 'rebates') {
    return loadRebates()
  }
  if (props.sub === 'orders') {
    return loadOrders()
  }
  if (props.sub === 'inventory') {
    return loadInventory()
  }
  if (props.sub === 'portal') {
    return loadPortal()
  }
  return loadDealers()
}

async function openDetail(item) {
  detail.open = true
  detail.loading = true
  detail.error = ''
  detail.dealer = item
  try {
    detail.dealer = await client.value.dealer(item.id)
  } catch (error) {
    detail.error = error.message
  } finally {
    detail.loading = false
  }
}

function openCreate() {
  form.error = ''
  form.open = true
}

async function submitCreate(body) {
  form.submitting = true
  form.error = ''
  try {
    const created = await client.value.createDealer(body)
    form.open = false
    showToast(`经销商 ${created.name} 准入申请已提交，状态：待准入`)
    await loadDealers()
    await openDetail(created)
  } catch (error) {
    form.error = error.message
  } finally {
    form.submitting = false
  }
}

function openApprove(item) {
  approve.error = ''
  approve.dealer = item
  approve.open = true
}

async function submitApprove(body) {
  approve.submitting = true
  approve.error = ''
  try {
    const updated = await client.value.approveDealer(approve.dealer.id, body)
    approve.open = false
    showToast(body.decision === 'REJECTED' ? '准入申请已驳回' : '准入审批通过，经销商状态更新为合作中')
    await loadDealers()
    if (detail.open) {
      detail.dealer = updated
    }
  } catch (error) {
    approve.error = error.message
  } finally {
    approve.submitting = false
  }
}

async function settleRebates(payload) {
  try {
    const result = await client.value.settleRebates(payload)
    showToast(`已结算 ${result.items?.length || payload.statementIds.length} 张返利结算单`)
    await loadRebates()
  } catch (error) {
    showToast(`结算失败：${error.message}`)
  }
}

async function confirmOrder(item) {
  try {
    await client.value.confirmChannelOrder(item.id)
    showToast(`渠道订单 ${item.no} 已确认`)
    await loadOrders()
  } catch (error) {
    showToast(`确认失败：${error.message}`)
  }
}

async function confirmInventory(item) {
  try {
    await client.value.confirmChannelInventory(item.id)
    showToast(`库存上报 ${item.dealerName} ${item.period} 已确认`)
    await loadInventory()
  } catch (error) {
    showToast(`确认失败：${error.message}`)
  }
}

function search(values) {
  Object.assign(filters, values)
  page.value = 1
  loadDealers()
}

function reset() {
  Object.assign(filters, { keyword: '', status: 'ALL', level: 'ALL' })
  page.value = 1
  loadDealers()
}

function searchOrders(values) {
  Object.assign(orderFilters, values)
  orderPage.value = 1
  loadOrders()
}

function resetOrders() {
  Object.assign(orderFilters, { keyword: '', status: 'ALL' })
  orderPage.value = 1
  loadOrders()
}

watch(() => props.sub, () => {
  page.value = 1
  orderPage.value = 1
  loadCurrent()
})

onMounted(loadCurrent)
</script>

<template>
  <div>
    <DealerListView
      v-if="sub === 'dealers'"
      :items="dealers.items"
      :total="dealers.total"
      :page="page"
      :size="size"
      :loading="dealers.loading"
      :error="dealers.error"
      :filters="filters"
      :summary="dealers.summary"
      :actions="createAction"
      :permission-notes="permissionNotes"
      @search="search"
      @reset="reset"
      @page-change="value => { page = value; loadDealers() }"
      @size-change="value => { size = value; page = 1; loadDealers() }"
      @view="openDetail"
      @create="openCreate"
      @approve="openApprove"
      @retry="loadDealers"
    />

    <PolicyView
      v-else-if="sub === 'policies'"
      :policies="policyState.policies"
      :rules="policyState.rules"
      :loading="policyState.loading"
      :error="policyState.error"
      @retry="loadPolicies"
    />

    <RebateView
      v-else-if="sub === 'rebates'"
      :statements="rebateState.items"
      :rules="rebateState.rules"
      :summary="rebateState.summary"
      :loading="rebateState.loading"
      :error="rebateState.error"
      :settle-action="settleAction"
      :permission-notes="permissionNotes"
      @settle="settleRebates"
      @retry="loadRebates"
    />

    <ChannelOrderView
      v-else-if="sub === 'orders'"
      :items="orderState.items"
      :total="orderState.total"
      :page="orderPage"
      :size="orderSize"
      :loading="orderState.loading"
      :error="orderState.error"
      :filters="orderFilters"
      :summary="orderState.summary"
      :actions="createAction"
      :permission-notes="permissionNotes"
      @search="searchOrders"
      @reset="resetOrders"
      @page-change="value => { orderPage = value; loadOrders() }"
      @size-change="value => { orderSize = value; orderPage = 1; loadOrders() }"
      @confirm="confirmOrder"
      @retry="loadOrders"
    />

    <ChannelInventoryView
      v-else-if="sub === 'inventory'"
      :items="inventoryState.items"
      :summary="inventoryState.summary"
      :loading="inventoryState.loading"
      :error="inventoryState.error"
      :actions="createAction"
      :permission-notes="permissionNotes"
      @confirm="confirmInventory"
      @retry="loadInventory"
    />

    <ChannelPortalView
      v-else
      :data="portalState.data"
      :loading="portalState.loading"
      :error="portalState.error"
      @retry="loadPortal"
    />

    <DrawerShell
      v-if="detail.open"
      :title="detail.dealer?.name || '经销商详情'"
      :subtitle="detail.dealer ? `${detail.dealer.no} · ${detail.dealer.region} · ${detail.dealer.city}` : ''"
      wide
      @close="detail.open = false"
    >
      <DealerDetail
        :dealer="detail.dealer"
        :loading="detail.loading"
        :error="detail.error"
        :actions="detailActions"
        @retry="detail.dealer && openDetail(detail.dealer)"
        @approve="openApprove(detail.dealer)"
      />
    </DrawerShell>

    <DealerFormDialog
      v-if="form.open"
      :submitting="form.submitting"
      :error="form.error"
      @close="form.open = false"
      @submit="submitCreate"
    />

    <DealerApproveDialog
      v-if="approve.open"
      :dealer="approve.dealer"
      :submitting="approve.submitting"
      :error="approve.error"
      @close="approve.open = false"
      @submit="submitApprove"
    />
  </div>
</template>
