<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import ServiceRequestList from './ServiceRequestList.vue'
import ServiceRequestDetail from './ServiceRequestDetail.vue'
import ServiceRecordView from './ServiceRecordView.vue'
import SparePartView from './SparePartView.vue'
import ServiceContractView from './ServiceContractView.vue'
import ServiceRequestFormDialog from './ServiceRequestFormDialog.vue'
import DispatchDialog from './DispatchDialog.vue'
import ResolveDialog from './ResolveDialog.vue'
import PartIssueDialog from './PartIssueDialog.vue'
import FollowUpDialog from './FollowUpDialog.vue'
import DrawerShell from '../DrawerShell.vue'
import { CRM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, serviceActionStates } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'requests' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('crm')

const filters = reactive({ keyword: '', status: 'ALL', priority: 'ALL', slaStatus: 'ALL' })
const recordFilters = reactive({ keyword: '', followUp: 'ALL', satisfaction: 'ALL' })
const page = ref(1)
const size = ref(10)
const recordPage = ref(1)
const recordSize = ref(10)

const requests = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const records = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const partsState = reactive({ parts: [], usages: [], summary: null, loading: false, error: '' })
const contractState = reactive({ contracts: [], plans: [], summary: null, loading: false, error: '' })

const engineers = ref([])
const partsCatalog = ref([])
const accounts = ref([])
const serviceContracts = ref([])
let optionsLoaded = false

const detail = reactive({ open: false, loading: false, error: '', data: null })
const form = reactive({ open: false, submitting: false, error: '' })
const dispatch = reactive({ open: false, submitting: false, error: '' })
const resolve = reactive({ open: false, submitting: false, error: '' })
const partDialog = reactive({ open: false, submitting: false, error: '' })
const followUp = reactive({ open: false, submitting: false, error: '' })

const createAction = computed(() => serviceActionStates(null, { permissionSet: props.permissionSet }))
const detailActions = computed(() => serviceActionStates(detail.data?.request || {}, { permissionSet: props.permissionSet }))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.SERVICE_WRITE,
  CRM_PERMISSIONS.SERVICE_DISPATCH
]))

async function loadRequests() {
  requests.loading = true
  requests.error = ''
  try {
    const data = await client.value.serviceRequests({ ...filters, page: page.value, size: size.value })
    requests.items = data.items || []
    requests.total = data.total || 0
    requests.summary = data.summary || null
  } catch (error) {
    requests.error = error.message
    requests.items = []
  } finally {
    requests.loading = false
  }
}

async function loadRecords() {
  records.loading = true
  records.error = ''
  try {
    const data = await client.value.serviceRecords({
      ...recordFilters,
      page: recordPage.value,
      size: recordSize.value
    })
    records.items = data.items || []
    records.total = data.total || 0
    records.summary = data.summary || null
  } catch (error) {
    records.error = error.message
    records.items = []
  } finally {
    records.loading = false
  }
}

async function loadParts() {
  partsState.loading = true
  partsState.error = ''
  try {
    const [parts, usages] = await Promise.all([
      client.value.serviceParts({}),
      client.value.servicePartUsages({ page: 1, size: 50 })
    ])
    partsState.parts = parts || []
    partsState.usages = usages.items || []
    partsState.summary = usages.summary || null
  } catch (error) {
    partsState.error = error.message
  } finally {
    partsState.loading = false
  }
}

async function loadContracts() {
  contractState.loading = true
  contractState.error = ''
  try {
    const [contractPage, plans] = await Promise.all([
      client.value.serviceContracts({}),
      client.value.servicePlans({})
    ])
    contractState.contracts = contractPage.items || []
    contractState.summary = contractPage.summary || null
    contractState.plans = plans || []
  } catch (error) {
    contractState.error = error.message
  } finally {
    contractState.loading = false
  }
}

function loadCurrent() {
  if (props.sub === 'parts') {
    return loadParts()
  }
  if (props.sub === 'records') {
    return loadRecords()
  }
  if (props.sub === 'contracts') {
    return loadContracts()
  }
  return loadRequests()
}

async function loadOptions() {
  if (optionsLoaded) {
    return
  }
  optionsLoaded = true
  try {
    const [engineerList, partList, accountPage, contractPage] = await Promise.all([
      client.value.serviceEngineers(),
      client.value.serviceParts({}),
      client.value.accounts({ page: 1, size: 100 }),
      client.value.serviceContracts({})
    ])
    engineers.value = engineerList || []
    partsCatalog.value = partList || []
    accounts.value = accountPage.items || []
    serviceContracts.value = contractPage.items || []
  } catch {
    optionsLoaded = false
  }
}

async function openDetail(item) {
  const id = typeof item === 'string' ? item : item.id
  detail.open = true
  detail.loading = true
  detail.error = ''
  try {
    detail.data = await client.value.serviceRequest(id)
  } catch (error) {
    detail.error = error.message
  } finally {
    detail.loading = false
  }
}

async function refreshDetail() {
  if (detail.data?.request?.id) {
    detail.data = await client.value.serviceRequest(detail.data.request.id)
  }
}

function openCreate() {
  form.error = ''
  form.open = true
  loadOptions()
}

async function submitCreate(body) {
  form.submitting = true
  form.error = ''
  try {
    const created = await client.value.createServiceRequest(body)
    form.open = false
    showToast(`服务工单 ${created.no} 已受理，SLA 计时开始`)
    await loadRequests()
    await openDetail(created)
  } catch (error) {
    form.error = error.message
  } finally {
    form.submitting = false
  }
}

function openDispatch() {
  dispatch.error = ''
  dispatch.open = true
  loadOptions()
}

async function submitDispatch(body) {
  dispatch.submitting = true
  dispatch.error = ''
  try {
    await client.value.dispatchServiceRequest(detail.data.request.id, body)
    dispatch.open = false
    showToast(`已派单至 ${body.engineerName || '工程师'}`)
    await refreshDetail()
    await loadRequests()
  } catch (error) {
    dispatch.error = error.message
  } finally {
    dispatch.submitting = false
  }
}

async function startRequest() {
  try {
    await client.value.startServiceRequest(detail.data.request.id)
    showToast('工单已开始处理')
    await refreshDetail()
    await loadRequests()
  } catch (error) {
    showToast(`开始处理失败：${error.message}`)
  }
}

function openResolve() {
  resolve.error = ''
  resolve.open = true
}

async function submitResolve(body) {
  resolve.submitting = true
  resolve.error = ''
  try {
    await client.value.resolveServiceRequest(detail.data.request.id, body)
    resolve.open = false
    showToast('解决方案已登记，工单状态更新为已解决')
    await refreshDetail()
    await loadRequests()
  } catch (error) {
    resolve.error = error.message
  } finally {
    resolve.submitting = false
  }
}

async function escalateRequest() {
  try {
    const reason = detail.data?.request?.slaHint || '按 SLA 预警手动升级'
    await client.value.escalateServiceRequest(detail.data.request.id, { reason })
    showToast('工单已升级并记录升级原因')
    await refreshDetail()
    await loadRequests()
  } catch (error) {
    showToast(`升级失败：${error.message}`)
  }
}

function openPart() {
  partDialog.error = ''
  partDialog.open = true
  loadOptions()
}

async function submitPart(body) {
  partDialog.submitting = true
  partDialog.error = ''
  try {
    const data = await client.value.issueServicePart(detail.data.request.id, body)
    detail.data = data
    partDialog.open = false
    showToast('备件已领用，库存实时扣减')
    await loadRequests()
  } catch (error) {
    partDialog.error = error.message
  } finally {
    partDialog.submitting = false
  }
}

function openFollowUp() {
  followUp.error = ''
  followUp.open = true
}

async function submitFollowUp(body) {
  followUp.submitting = true
  followUp.error = ''
  try {
    const data = await client.value.followUpServiceRequest(detail.data.request.id, body)
    detail.data = data
    followUp.open = false
    showToast('回访已登记，满意度已归档')
    await loadRequests()
    if (props.sub === 'records') {
      await loadRecords()
    }
  } catch (error) {
    followUp.error = error.message
  } finally {
    followUp.submitting = false
  }
}

async function closeRequest() {
  try {
    await client.value.closeServiceRequest(detail.data.request.id)
    showToast('工单已关闭归档')
    await refreshDetail()
    await loadRequests()
  } catch (error) {
    showToast(`关闭失败：${error.message}`)
  }
}

function search(values) {
  Object.assign(filters, values)
  page.value = 1
  loadRequests()
}

function reset() {
  Object.assign(filters, { keyword: '', status: 'ALL', priority: 'ALL', slaStatus: 'ALL' })
  page.value = 1
  loadRequests()
}

function searchRecords(values) {
  Object.assign(recordFilters, values)
  recordPage.value = 1
  loadRecords()
}

function resetRecords() {
  Object.assign(recordFilters, { keyword: '', followUp: 'ALL', satisfaction: 'ALL' })
  recordPage.value = 1
  loadRecords()
}

watch(() => props.sub, () => {
  page.value = 1
  recordPage.value = 1
  loadCurrent()
})

onMounted(loadCurrent)
</script>

<template>
  <div>
    <ServiceRequestList
      v-if="sub === 'requests'"
      :items="requests.items"
      :total="requests.total"
      :page="page"
      :size="size"
      :loading="requests.loading"
      :error="requests.error"
      :filters="filters"
      :summary="requests.summary"
      :actions="createAction"
      :permission-notes="permissionNotes"
      @search="search"
      @reset="reset"
      @page-change="value => { page = value; loadRequests() }"
      @size-change="value => { size = value; page = 1; loadRequests() }"
      @view="openDetail"
      @create="openCreate"
      @retry="loadRequests"
    />

    <SparePartView
      v-else-if="sub === 'parts'"
      :parts="partsState.parts"
      :usages="partsState.usages"
      :summary="partsState.summary"
      :loading="partsState.loading"
      :error="partsState.error"
      :can-issue="permissionSet.has(CRM_PERMISSIONS.SERVICE_WRITE)"
      @retry="loadParts"
    />

    <ServiceRecordView
      v-else-if="sub === 'records'"
      :items="records.items"
      :total="records.total"
      :page="recordPage"
      :size="recordSize"
      :summary="records.summary"
      :loading="records.loading"
      :error="records.error"
      :filters="recordFilters"
      @search="searchRecords"
      @reset="resetRecords"
      @page-change="value => { recordPage = value; loadRecords() }"
      @size-change="value => { recordSize = value; recordPage = 1; loadRecords() }"
      @view="item => openDetail(item.requestId)"
      @retry="loadRecords"
    />

    <ServiceContractView
      v-else
      :contracts="contractState.contracts"
      :summary="contractState.summary"
      :plans="contractState.plans"
      :loading="contractState.loading"
      :error="contractState.error"
      @retry="loadContracts"
    />

    <DrawerShell
      v-if="detail.open"
      :title="detail.data?.request?.no || '服务工单详情'"
      :subtitle="`${detail.data?.request?.accountName || ''} · ${detail.data?.request?.product || ''}`"
      wide
      @close="detail.open = false"
    >
      <ServiceRequestDetail
        :detail="detail.data"
        :loading="detail.loading"
        :error="detail.error"
        :actions="detailActions"
        @retry="refreshDetail"
        @dispatch="openDispatch"
        @start="startRequest"
        @resolve="openResolve"
        @escalate="escalateRequest"
        @part="openPart"
        @follow-up="openFollowUp"
        @close="closeRequest"
      />
    </DrawerShell>

    <ServiceRequestFormDialog
      v-if="form.open"
      :accounts="accounts"
      :contracts="serviceContracts"
      :submitting="form.submitting"
      :error="form.error"
      @close="form.open = false"
      @submit="submitCreate"
    />

    <DispatchDialog
      v-if="dispatch.open"
      :request="detail.data?.request"
      :engineers="engineers"
      :submitting="dispatch.submitting"
      :error="dispatch.error"
      @close="dispatch.open = false"
      @submit="submitDispatch"
    />

    <ResolveDialog
      v-if="resolve.open"
      :request="detail.data?.request"
      :submitting="resolve.submitting"
      :error="resolve.error"
      @close="resolve.open = false"
      @submit="submitResolve"
    />

    <PartIssueDialog
      v-if="partDialog.open"
      :request="detail.data?.request"
      :parts="partsCatalog"
      :submitting="partDialog.submitting"
      :error="partDialog.error"
      @close="partDialog.open = false"
      @submit="submitPart"
    />

    <FollowUpDialog
      v-if="followUp.open"
      :request="detail.data?.request"
      :submitting="followUp.submitting"
      :error="followUp.error"
      @close="followUp.open = false"
      @submit="submitFollowUp"
    />
  </div>
</template>
