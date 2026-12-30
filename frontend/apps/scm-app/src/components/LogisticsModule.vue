<script setup>
import { computed, inject, onMounted, reactive, watch } from 'vue'
import CarrierView from './logistics/CarrierView.vue'
import TransportPlanView from './logistics/TransportPlanView.vue'
import WaybillView from './logistics/WaybillView.vue'
import FreightSettlementView from './logistics/FreightSettlementView.vue'
import LogisticsExceptionView from './logistics/LogisticsExceptionView.vue'
import { SCM_PERMISSIONS } from '../constants'
import { missingPermissionNotes } from '../permissions'

const props = defineProps({
  sub: { type: String, default: 'carriers' }
})

const ctx = inject('scm')
const client = ctx.client
const permissionSet = computed(() => ctx.permissionSet.value)

const carriers = reactive({
  items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null,
  filters: { keyword: '', status: 'ALL', mode: 'ALL' }
})
const carrierLanes = reactive({ items: [], loading: false, error: '', carrierId: '' })

const plans = reactive({
  items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null,
  filters: { keyword: '', status: 'ALL', carrierId: 'ALL' },
  selected: null, selectedLoading: false, selectedError: ''
})

const waybills = reactive({
  items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null,
  filters: { keyword: '', status: 'ALL', carrierId: 'ALL' },
  selected: null, selectedLoading: false, selectedError: ''
})

const freight = reactive({
  items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null,
  filters: { keyword: '', status: 'ALL', carrierId: 'ALL' },
  selected: null
})

const exceptions = reactive({
  items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null,
  filters: { keyword: '', status: 'ALL', type: 'ALL' },
  selected: null
})

const permissionNotes = computed(() => missingPermissionNotes(permissionSet.value, [
  SCM_PERMISSIONS.LOGISTICS_WRITE,
  SCM_PERMISSIONS.LOGISTICS_SETTLE,
  SCM_PERMISSIONS.LOGISTICS_CLAIM
]))

function applyResult(target, data, fallback) {
  target.items = data.items || []
  target.total = data.total || 0
  target.page = data.page || target.page
  target.summary = data.summary || null
  if (fallback && !target.items.length) {
    target.page = 1
  }
}

async function loadCarriers(page = carriers.page) {
  carriers.loading = true
  carriers.error = ''
  try {
    applyResult(carriers, await client.value.carriers({ ...carriers.filters, page, size: carriers.size }))
  } catch (e) {
    carriers.error = e.message || '承运商加载失败'
  } finally {
    carriers.loading = false
  }
}

async function loadCarrierLanes(carrierId) {
  carrierLanes.carrierId = carrierId
  carrierLanes.loading = true
  carrierLanes.error = ''
  try {
    carrierLanes.items = await client.value.carrierLanes(carrierId)
  } catch (e) {
    carrierLanes.items = []
    carrierLanes.error = e.message || '线路加载失败'
  } finally {
    carrierLanes.loading = false
  }
}

async function loadPlans(page = plans.page) {
  plans.loading = true
  plans.error = ''
  try {
    applyResult(plans, await client.value.transportPlans({ ...plans.filters, page, size: plans.size }))
  } catch (e) {
    plans.error = e.message || '运输计划加载失败'
  } finally {
    plans.loading = false
  }
}

async function loadPlanDetail(id) {
  plans.selectedLoading = true
  plans.selectedError = ''
  try {
    plans.selected = await client.value.transportPlan(id)
  } catch (e) {
    plans.selected = null
    plans.selectedError = e.message || '运输计划明细加载失败'
  } finally {
    plans.selectedLoading = false
  }
}

async function loadWaybills(page = waybills.page) {
  waybills.loading = true
  waybills.error = ''
  try {
    applyResult(waybills, await client.value.waybills({ ...waybills.filters, page, size: waybills.size }))
  } catch (e) {
    waybills.error = e.message || '运单加载失败'
  } finally {
    waybills.loading = false
  }
}

async function loadWaybillDetail(id) {
  waybills.selectedLoading = true
  waybills.selectedError = ''
  try {
    waybills.selected = await client.value.waybill(id)
  } catch (e) {
    waybills.selected = null
    waybills.selectedError = e.message || '运单详情加载失败'
  } finally {
    waybills.selectedLoading = false
  }
}

async function loadFreight(page = freight.page) {
  freight.loading = true
  freight.error = ''
  try {
    applyResult(freight, await client.value.freightStatements({ ...freight.filters, page, size: freight.size }))
    if (freight.selected) {
      freight.selected = freight.items.find(item => item.id === freight.selected.id) || null
    }
  } catch (e) {
    freight.error = e.message || '运费账单加载失败'
  } finally {
    freight.loading = false
  }
}

async function loadExceptions(page = exceptions.page) {
  exceptions.loading = true
  exceptions.error = ''
  try {
    applyResult(exceptions, await client.value.logisticsExceptions({ ...exceptions.filters, page, size: exceptions.size }))
    if (exceptions.selected) {
      exceptions.selected = exceptions.items.find(item => item.id === exceptions.selected.id) || null
    }
  } catch (e) {
    exceptions.error = e.message || '运输异常加载失败'
  } finally {
    exceptions.loading = false
  }
}

function loadCurrent() {
  if (!carriers.items.length) {
    loadCarriers(1)
  }
  if (props.sub === 'carriers') {
    loadCarriers(carriers.page)
  } else if (props.sub === 'plans') {
    loadPlans(1)
  } else if (props.sub === 'waybills') {
    loadWaybills(1)
  } else if (props.sub === 'freight') {
    loadFreight(1)
  } else {
    if (!waybills.items.length) {
      loadWaybills(1)
    }
    loadExceptions(1)
  }
}

async function onCreateLane(carrierId, payload) {
  try {
    await client.value.createCarrierLane(carrierId, payload)
    ctx.showToast(`线路「${payload.code}」已新增`)
    await Promise.all([loadCarrierLanes(carrierId), loadCarriers(carriers.page)])
  } catch (e) {
    ctx.showToast(e.message || '线路新增失败')
  }
}

async function onToggleCarrier(item) {
  const next = item.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE'
  try {
    await client.value.updateCarrierStatus(item.id, next)
    ctx.showToast(next === 'SUSPENDED' ? `承运商「${item.name}」已停用` : `承运商「${item.name}」已启用`)
    await loadCarriers(carriers.page)
  } catch (e) {
    ctx.showToast(e.message || '承运商状态更新失败')
  }
}

async function onCreatePlan(payload) {
  try {
    const created = await client.value.createTransportPlan(payload)
    ctx.showToast(`运输计划 ${created.no} 已创建，待配载`)
    await loadPlans(1)
    loadPlanDetail(created.id)
  } catch (e) {
    ctx.showToast(e.message || '运输计划创建失败')
  }
}

async function onDispatch(plan) {
  try {
    const updated = await client.value.dispatchTransportPlan(plan.id)
    ctx.showToast(`运输计划 ${updated.no} 已发运，运单已同步`)
    await Promise.all([loadPlans(plans.page), loadWaybills(1)])
    if (plans.selected?.id === plan.id) {
      plans.selected = updated
    }
  } catch (e) {
    ctx.showToast(e.message || '运输计划发运失败')
  }
}

async function onAdvanceWaybill(item) {
  try {
    const updated = await client.value.advanceWaybill(item.id, { operator: ctx.userName })
    waybills.selected = updated
    ctx.showToast(`运单 ${updated.no} 已推进至「${updated.latestNode?.node || updated.status}」`)
    await loadWaybills(waybills.page)
  } catch (e) {
    ctx.showToast(e.message || '运单节点推进失败')
  }
}

async function onSignWaybill(item) {
  try {
    const updated = await client.value.signWaybill(item.id, { signer: item.consignee })
    waybills.selected = updated
    ctx.showToast(`运单 ${updated.no} 已签收`)
    await loadWaybills(waybills.page)
  } catch (e) {
    ctx.showToast(e.message || '运单签收失败')
  }
}

async function onConfirmFreight(item) {
  try {
    const updated = await client.value.confirmFreightStatement(item.id)
    ctx.showToast(`账单 ${updated.no} 已确认对账，差异已清零`)
    await loadFreight(freight.page)
  } catch (e) {
    ctx.showToast(e.message || '对账确认失败')
  }
}

async function onDisputeFreight(item, reason) {
  try {
    const updated = await client.value.disputeFreightStatement(item.id, { reason })
    ctx.showToast(`账单 ${updated.no} 已提交差异申诉`)
    await loadFreight(freight.page)
  } catch (e) {
    ctx.showToast(e.message || '差异申诉失败')
  }
}

async function onCreateException(payload) {
  try {
    const created = await client.value.createLogisticsException(payload)
    ctx.showToast(`异常单 ${created.no} 已上报`)
    await loadExceptions(1)
    exceptions.selected = created
  } catch (e) {
    ctx.showToast(e.message || '异常上报失败')
  }
}

async function onHandleException(item) {
  try {
    const updated = await client.value.handleLogisticsException(item.id, {
      resolution: '已联系承运商现场处理并同步货主'
    })
    exceptions.selected = updated
    ctx.showToast(`异常单 ${updated.no} 已进入${updated.status === 'CLOSED' ? '结案' : '处理中'}`)
    await loadExceptions(exceptions.page)
  } catch (e) {
    ctx.showToast(e.message || '异常处理失败')
  }
}

async function onClaimException(item, payload) {
  try {
    const updated = await client.value.claimLogisticsException(item.id, payload)
    exceptions.selected = updated
    ctx.showToast(`异常单 ${updated.no} 已核定赔付 ${payload.approvedAmount} 元`)
    await loadExceptions(exceptions.page)
  } catch (e) {
    ctx.showToast(e.message || '赔付登记失败')
  }
}

function selectCarrier(id) {
  loadCarrierLanes(id)
}

function selectPlan(id) {
  loadPlanDetail(id)
}

function selectWaybill(id) {
  loadWaybillDetail(id)
}

function selectFreight(item) {
  freight.selected = item
}

function selectException(item) {
  exceptions.selected = item
}

watch(() => props.sub, () => {
  plans.selected = null
  waybills.selected = null
  freight.selected = null
  exceptions.selected = null
  loadCurrent()
})

onMounted(loadCurrent)

defineExpose({ loadCarriers, loadCarrierLanes })
</script>

<template>
  <section class="scm-module">
    <CarrierView
      v-if="sub === 'carriers'"
      :carriers="carriers"
      :lanes="carrierLanes"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(carriers.filters, value); loadCarriers(1) }"
      @page-change="page => loadCarriers(page)"
      @size-change="size => { carriers.size = size; loadCarriers(1) }"
      @select="selectCarrier"
      @create-lane="onCreateLane"
      @toggle-status="onToggleCarrier"
      @retry="loadCarriers(carriers.page)"
      @retry-lanes="loadCarrierLanes(carrierLanes.carrierId)"
    />

    <TransportPlanView
      v-else-if="sub === 'plans'"
      :plans="plans"
      :carriers="carriers.items"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(plans.filters, value); loadPlans(1) }"
      @page-change="page => loadPlans(page)"
      @size-change="size => { plans.size = size; loadPlans(1) }"
      @open="selectPlan"
      @create="onCreatePlan"
      @dispatch="onDispatch"
      @back="plans.selected = null; loadPlans(plans.page)"
      @retry="loadPlans(plans.page)"
      @retry-detail="plans.selected && loadPlanDetail(plans.selected.id)"
    />

    <WaybillView
      v-else-if="sub === 'waybills'"
      :waybills="waybills"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(waybills.filters, value); loadWaybills(1) }"
      @page-change="page => loadWaybills(page)"
      @size-change="size => { waybills.size = size; loadWaybills(1) }"
      @open="selectWaybill"
      @advance="onAdvanceWaybill"
      @sign="onSignWaybill"
      @back="waybills.selected = null; loadWaybills(waybills.page)"
      @retry="loadWaybills(waybills.page)"
      @retry-detail="waybills.selected && loadWaybillDetail(waybills.selected.id)"
    />

    <FreightSettlementView
      v-else-if="sub === 'freight'"
      :freight="freight"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(freight.filters, value); loadFreight(1) }"
      @page-change="page => loadFreight(page)"
      @size-change="size => { freight.size = size; loadFreight(1) }"
      @select="selectFreight"
      @confirm="onConfirmFreight"
      @dispute="onDisputeFreight"
      @retry="loadFreight(freight.page)"
    />

    <LogisticsExceptionView
      v-else
      :exceptions="exceptions"
      :waybills="waybills.items"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(exceptions.filters, value); loadExceptions(1) }"
      @page-change="page => loadExceptions(page)"
      @size-change="size => { exceptions.size = size; loadExceptions(1) }"
      @select="selectException"
      @create="onCreateException"
      @handle="onHandleException"
      @claim="onClaimException"
      @retry="loadExceptions(exceptions.page)"
    />
  </section>
</template>
