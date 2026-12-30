<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import QuoteListView from './QuoteListView.vue'
import QuoteDetail from './QuoteDetail.vue'
import QuoteFormDialog from './QuoteFormDialog.vue'
import QuoteConvertDialog from './QuoteConvertDialog.vue'
import ContractListView from './ContractListView.vue'
import ContractDetail from './ContractDetail.vue'
import DrawerShell from '../DrawerShell.vue'
import { CRM_PERMISSIONS } from '../../constants'
import {
  contractActionStates,
  missingPermissionNotes,
  quoteActionStates
} from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'quotes' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true },
  focusQuoteId: { type: String, default: '' },
  focusContractId: { type: String, default: '' }
})

const emit = defineEmits(['focus-consumed'])

const { client, showToast } = inject('crm')

const filters = reactive({ keyword: '', status: 'ALL' })
const page = ref(1)
const size = ref(10)

const quotes = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const quoteDetail = reactive({ open: false, loading: false, error: '', quote: null })
const quoteForm = reactive({ open: false, mode: 'create', submitting: false, error: '', initial: null })
const convertState = reactive({ open: false, submitting: false, error: '' })

const contracts = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const contractFilters = reactive({ keyword: '', status: 'ALL' })
const contractPage = ref(1)
const contractSize = ref(10)
const contractDetail = reactive({ open: false, loading: false, error: '', contract: null })

const accounts = ref([])
const opportunities = ref([])

const quoteActions = computed(() => ({
  create: quoteActionStates(null, { permissionSet: props.permissionSet }).create,
  forQuote: quote => quoteActionStates(quote, { permissionSet: props.permissionSet })
}))

const contractActions = computed(() => ({
  forContract: contract => contractActionStates(contract, { permissionSet: props.permissionSet })
}))

const quotePermissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.QUOTE_WRITE,
  CRM_PERMISSIONS.QUOTE_APPROVE
]))

const contractPermissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.CONTRACT_WRITE,
  CRM_PERMISSIONS.CONTRACT_SIGN
]))

async function loadQuotes() {
  quotes.loading = true
  quotes.error = ''
  try {
    const data = await client.value.quotes({ ...filters, page: page.value, size: size.value })
    quotes.items = data.items || []
    quotes.total = data.total || 0
    quotes.summary = data.summary || null
  } catch (error) {
    quotes.error = error.message
    quotes.items = []
  } finally {
    quotes.loading = false
  }
}

async function loadContracts() {
  contracts.loading = true
  contracts.error = ''
  try {
    const data = await client.value.contracts({
      ...contractFilters,
      page: contractPage.value,
      size: contractSize.value
    })
    contracts.items = data.items || []
    contracts.total = data.total || 0
    contracts.summary = data.summary || null
  } catch (error) {
    contracts.error = error.message
    contracts.items = []
  } finally {
    contracts.loading = false
  }
}

async function loadOptions() {
  try {
    const [accountPage, opportunityPage] = await Promise.all([
      client.value.accounts({ page: 1, size: 100 }),
      client.value.opportunities({})
    ])
    accounts.value = accountPage.items || []
    opportunities.value = opportunityPage.items || []
  } catch {
    accounts.value = []
    opportunities.value = []
  }
}

async function openQuote(item) {
  quoteDetail.open = true
  quoteDetail.loading = true
  quoteDetail.error = ''
  quoteDetail.quote = item
  try {
    quoteDetail.quote = await client.value.quote(item.id)
  } catch (error) {
    quoteDetail.error = error.message
  } finally {
    quoteDetail.loading = false
  }
}

async function openContract(item) {
  contractDetail.open = true
  contractDetail.loading = true
  contractDetail.error = ''
  contractDetail.contract = item
  try {
    contractDetail.contract = await client.value.contract(item.id)
  } catch (error) {
    contractDetail.error = error.message
  } finally {
    contractDetail.loading = false
  }
}

function openCreateQuote() {
  quoteForm.mode = 'create'
  quoteForm.initial = null
  quoteForm.error = ''
  quoteForm.open = true
  loadOptions()
}

function openNewVersion() {
  quoteForm.mode = 'version'
  quoteForm.initial = quoteDetail.quote
  quoteForm.error = ''
  quoteForm.open = true
}

async function submitQuote(body) {
  quoteForm.submitting = true
  quoteForm.error = ''
  try {
    if (quoteForm.mode === 'version') {
      const updated = await client.value.createQuoteVersion(quoteForm.initial.id, body)
      quoteForm.open = false
      quoteDetail.quote = updated
      showToast(`已生成报价版本 V${updated.version}`)
    } else {
      const created = await client.value.createQuote(body)
      quoteForm.open = false
      showToast(`报价单 ${created.no} 已创建`)
      quoteDetail.open = true
      quoteDetail.quote = created
    }
    await loadQuotes()
  } catch (error) {
    quoteForm.error = error.message
  } finally {
    quoteForm.submitting = false
  }
}

async function submitQuoteApproval() {
  try {
    quoteDetail.quote = await client.value.submitQuote(quoteDetail.quote.id)
    showToast('报价已提交审批')
    await loadQuotes()
  } catch (error) {
    showToast(`提交失败：${error.message}`)
  }
}

async function approveQuote(payload) {
  try {
    quoteDetail.quote = await client.value.approveQuote(quoteDetail.quote.id, payload)
    showToast(payload.decision === 'REJECT' ? '报价已驳回' : '报价已审批通过')
    await loadQuotes()
  } catch (error) {
    showToast(`审批失败：${error.message}`)
  }
}

function openConvert() {
  convertState.open = true
  convertState.error = ''
}

async function submitConvert(body) {
  convertState.submitting = true
  convertState.error = ''
  try {
    const contract = await client.value.convertQuote(quoteDetail.quote.id, body)
    convertState.open = false
    quoteDetail.open = false
    showToast(`已生成销售合同 ${contract.no}`)
    await Promise.all([loadQuotes(), loadContracts()])
  } catch (error) {
    convertState.error = error.message
  } finally {
    convertState.submitting = false
  }
}

async function submitContract() {
  try {
    contractDetail.contract = await client.value.submitContract(contractDetail.contract.id)
    showToast('合同已提交签署')
    await loadContracts()
  } catch (error) {
    showToast(`提交失败：${error.message}`)
  }
}

async function signContract(payload) {
  try {
    contractDetail.contract = await client.value.signContract(contractDetail.contract.id, payload)
    showToast('合同已签署')
    await loadContracts()
  } catch (error) {
    showToast(`签署失败：${error.message}`)
  }
}

async function closeContract() {
  try {
    contractDetail.contract = await client.value.closeContract(contractDetail.contract.id)
    showToast('合同已关闭')
    await loadContracts()
  } catch (error) {
    showToast(`关闭失败：${error.message}`)
  }
}

async function quickSign(item) {
  contractDetail.open = true
  contractDetail.contract = item
  contractDetail.loading = false
  contractDetail.error = ''
  try {
    const detail = await client.value.contract(item.id)
    contractDetail.contract = detail
  } catch (error) {
    contractDetail.error = error.message
  }
}

function changeQuotePage(value) {
  page.value = value
  loadQuotes()
}

function changeQuoteSize(value) {
  size.value = value
  page.value = 1
  loadQuotes()
}

function changeContractPage(value) {
  contractPage.value = value
  loadContracts()
}

function changeContractSize(value) {
  contractSize.value = value
  contractPage.value = 1
  loadContracts()
}

function quoteSearch(values) {
  Object.assign(filters, values)
  page.value = 1
  loadQuotes()
}

function quoteReset() {
  Object.assign(filters, { keyword: '', status: 'ALL' })
  page.value = 1
  loadQuotes()
}

function contractSearch(values) {
  Object.assign(contractFilters, values)
  contractPage.value = 1
  loadContracts()
}

function contractReset() {
  Object.assign(contractFilters, { keyword: '', status: 'ALL' })
  contractPage.value = 1
  loadContracts()
}

watch(() => props.sub, value => {
  if (value === 'quotes' && !quotes.items.length) {
    loadQuotes()
  }
  if (value === 'contracts' && !contracts.items.length) {
    loadContracts()
  }
})

watch(() => props.focusQuoteId, async value => {
  if (!value) {
    return
  }
  if (!quotes.items.length) {
    await loadQuotes()
  }
  const found = quotes.items.find(item => item.id === value)
  if (found) {
    await openQuote(found)
  }
  emit('focus-consumed')
}, { immediate: true })

watch(() => props.focusContractId, async value => {
  if (!value) {
    return
  }
  if (!contracts.items.length) {
    await loadContracts()
  }
  const found = contracts.items.find(item => item.id === value)
  if (found) {
    await openContract(found)
  }
  emit('focus-consumed')
}, { immediate: true })

onMounted(() => {
  if (props.sub === 'contracts') {
    loadContracts()
  } else {
    loadQuotes()
  }
  loadOptions()
})
</script>

<template>
  <div>
    <QuoteListView
      v-if="sub === 'quotes'"
      :items="quotes.items"
      :total="quotes.total"
      :page="page"
      :size="size"
      :loading="quotes.loading"
      :error="quotes.error"
      :filters="filters"
      :summary="quotes.summary"
      :actions="quoteActions"
      :permission-notes="quotePermissionNotes"
      @search="quoteSearch"
      @reset="quoteReset"
      @page-change="changeQuotePage"
      @size-change="changeQuoteSize"
      @view="openQuote"
      @create="openCreateQuote"
      @retry="loadQuotes"
    />

    <ContractListView
      v-else
      :items="contracts.items"
      :total="contracts.total"
      :page="contractPage"
      :size="contractSize"
      :loading="contracts.loading"
      :error="contracts.error"
      :filters="contractFilters"
      :summary="contracts.summary"
      :can-sign="permissionSet.has(CRM_PERMISSIONS.CONTRACT_SIGN)"
      :permission-notes="contractPermissionNotes"
      @search="contractSearch"
      @reset="contractReset"
      @page-change="changeContractPage"
      @size-change="changeContractSize"
      @view="openContract"
      @sign="quickSign"
      @retry="loadContracts"
    />

    <DrawerShell
      v-if="quoteDetail.open"
      :title="quoteDetail.quote?.no || '报价详情'"
      :subtitle="quoteDetail.quote?.accountName || ''"
      wide
      @close="quoteDetail.open = false"
    >
      <QuoteDetail
        :quote="quoteDetail.quote"
        :loading="quoteDetail.loading"
        :error="quoteDetail.error"
        :actions="quoteActions.forQuote(quoteDetail.quote || {})"
        @retry="quoteDetail.quote && openQuote(quoteDetail.quote)"
        @submit-approval="submitQuoteApproval"
        @approve="approveQuote"
        @new-version="openNewVersion"
        @convert="openConvert"
      />
    </DrawerShell>

    <DrawerShell
      v-if="contractDetail.open"
      :title="contractDetail.contract?.name || '销售合同'"
      :subtitle="`${contractDetail.contract?.no || ''} · ${contractDetail.contract?.accountName || ''}`"
      wide
      @close="contractDetail.open = false"
    >
      <ContractDetail
        :contract="contractDetail.contract"
        :loading="contractDetail.loading"
        :error="contractDetail.error"
        :actions="contractActions.forContract(contractDetail.contract || {})"
        @retry="contractDetail.contract && openContract(contractDetail.contract)"
        @submit="submitContract"
        @sign="signContract"
        @close-contract="closeContract"
      />
    </DrawerShell>

    <QuoteFormDialog
      v-if="quoteForm.open"
      :accounts="accounts"
      :opportunities="opportunities"
      :initial="quoteForm.initial"
      :mode="quoteForm.mode"
      :submitting="quoteForm.submitting"
      :error="quoteForm.error"
      @close="quoteForm.open = false"
      @submit="submitQuote"
    />

    <QuoteConvertDialog
      v-if="convertState.open"
      :quote="quoteDetail.quote"
      :submitting="convertState.submitting"
      :error="convertState.error"
      @close="convertState.open = false"
      @submit="submitConvert"
    />
  </div>
</template>
