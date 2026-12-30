<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import LeadListView from './LeadListView.vue'
import LeadDetail from './LeadDetail.vue'
import LeadFormDialog from './LeadFormDialog.vue'
import LeadConvertDialog from './LeadConvertDialog.vue'
import OpportunityBoard from './OpportunityBoard.vue'
import OpportunityDetail from './OpportunityDetail.vue'
import OpportunityFormDialog from './OpportunityFormDialog.vue'
import DrawerShell from '../DrawerShell.vue'
import { CRM_PERMISSIONS, LOSS_REASONS } from '../../constants'
import {
  leadActionStates,
  missingPermissionNotes,
  opportunityActionStates
} from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'leads' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true },
  focusId: { type: String, default: '' }
})

const emit = defineEmits(['sub-change', 'focus-consumed'])

const { client, showToast } = inject('crm')

const filters = reactive({ keyword: '', status: 'ALL', source: 'ALL', owner: 'ALL' })
const page = ref(1)
const size = ref(10)

const leads = reactive({ items: [], total: 0, summary: null, loading: false, error: '' })
const leadDetail = reactive({ open: false, loading: false, error: '', lead: null })
const leadForm = reactive({ open: false, submitting: false, error: '', initial: null })
const convertState = reactive({ open: false, submitting: false, error: '', lead: null })
const closeState = reactive({ open: false, lead: null, reason: 'TIMING' })

const board = reactive({ items: [], summary: null, loading: false, error: '' })
const oppDetail = reactive({ open: false, loading: false, error: '', opportunity: null })
const oppForm = reactive({ open: false, submitting: false, error: '' })
const accounts = ref([])

const leadActions = computed(() => ({
  create: leadActionStates(null, { permissionSet: props.permissionSet }).create,
  forLead: lead => leadActionStates(lead, { permissionSet: props.permissionSet })
}))

const opportunityActions = computed(() => ({
  create: opportunityActionStates(null, { permissionSet: props.permissionSet }).create,
  forOpp: opportunity => opportunityActionStates(opportunity, { permissionSet: props.permissionSet })
}))

const leadPermissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.LEAD_WRITE,
  CRM_PERMISSIONS.LEAD_CONVERT
]))

const oppPermissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [
  CRM_PERMISSIONS.OPPORTUNITY_WRITE,
  CRM_PERMISSIONS.OPPORTUNITY_CLOSE
]))

async function loadLeads() {
  leads.loading = true
  leads.error = ''
  try {
    const data = await client.value.leads({ ...filters, page: page.value, size: size.value })
    leads.items = data.items || []
    leads.total = data.total || 0
    leads.summary = data.summary || null
  } catch (error) {
    leads.error = error.message
    leads.items = []
  } finally {
    leads.loading = false
  }
}

async function loadBoard() {
  board.loading = true
  board.error = ''
  try {
    const data = await client.value.opportunities({})
    board.items = data.items || []
    board.summary = data.summary || null
  } catch (error) {
    board.error = error.message
    board.items = []
  } finally {
    board.loading = false
  }
}

async function loadAccounts() {
  try {
    const data = await client.value.accounts({ page: 1, size: 100 })
    accounts.value = data.items || []
  } catch {
    accounts.value = []
  }
}

function search(values) {
  Object.assign(filters, values)
  page.value = 1
  loadLeads()
}

function reset() {
  Object.assign(filters, { keyword: '', status: 'ALL', source: 'ALL', owner: 'ALL' })
  page.value = 1
  loadLeads()
}

function changePage(value) {
  page.value = value
  loadLeads()
}

function changeSize(value) {
  size.value = value
  page.value = 1
  loadLeads()
}

async function openLead(item) {
  leadDetail.open = true
  leadDetail.loading = true
  leadDetail.error = ''
  leadDetail.lead = item
  try {
    leadDetail.lead = await client.value.lead(item.id)
  } catch (error) {
    leadDetail.error = error.message
  } finally {
    leadDetail.loading = false
  }
}

async function openOpportunity(item) {
  oppDetail.open = true
  oppDetail.loading = true
  oppDetail.error = ''
  oppDetail.opportunity = item
  try {
    oppDetail.opportunity = await client.value.opportunity(item.id)
  } catch (error) {
    oppDetail.error = error.message
  } finally {
    oppDetail.loading = false
  }
}

function openCreateLead() {
  leadForm.initial = null
  leadForm.error = ''
  leadForm.open = true
}

function openEditLead(lead) {
  leadForm.initial = lead
  leadForm.error = ''
  leadForm.open = true
}

async function submitLead(body) {
  leadForm.submitting = true
  leadForm.error = ''
  try {
    if (leadForm.initial) {
      await client.value.updateLead(leadForm.initial.id, body)
      showToast('线索已更新')
    } else {
      await client.value.createLead(body)
      showToast('线索已创建')
    }
    leadForm.open = false
    await loadLeads()
    if (leadDetail.open && leadForm.initial) {
      await openLead({ id: leadForm.initial.id })
    }
  } catch (error) {
    leadForm.error = error.message
  } finally {
    leadForm.submitting = false
  }
}

function openConvert(lead) {
  convertState.lead = lead
  convertState.error = ''
  convertState.open = true
}

async function submitConvert(body) {
  convertState.submitting = true
  convertState.error = ''
  try {
    const result = await client.value.convertLead(convertState.lead.id, body)
    convertState.open = false
    leadDetail.open = false
    showToast(`线索已转为客户「${result.account.name}」`)
    await Promise.all([loadLeads(), loadAccounts()])
  } catch (error) {
    convertState.error = error.message
  } finally {
    convertState.submitting = false
  }
}

function openCloseLead(lead) {
  closeState.lead = lead
  closeState.reason = 'TIMING'
  closeState.open = true
}

async function submitCloseLead() {
  try {
    await client.value.closeLead(closeState.lead.id, { reason: closeState.reason })
    closeState.open = false
    leadDetail.open = false
    showToast('线索已标记失效')
    await loadLeads()
  } catch (error) {
    showToast(`操作失败：${error.message}`)
  }
}

function openCreateOpportunity() {
  oppForm.error = ''
  oppForm.open = true
  if (!accounts.value.length) {
    loadAccounts()
  }
}

async function submitOpportunity(body) {
  oppForm.submitting = true
  oppForm.error = ''
  try {
    await client.value.createOpportunity(body)
    oppForm.open = false
    showToast('商机已创建')
    await loadBoard()
  } catch (error) {
    oppForm.error = error.message
  } finally {
    oppForm.submitting = false
  }
}

async function advanceOpportunity({ item, stage }) {
  try {
    await client.value.advanceOpportunity(item.id, { stage })
    showToast(`商机已推进至${stage}`)
    await loadBoard()
    if (oppDetail.open && oppDetail.opportunity?.id === item.id) {
      await openOpportunity(item)
    }
  } catch (error) {
    showToast(`阶段推进失败：${error.message}`)
  }
}

async function updateProbability(value) {
  if (!oppDetail.opportunity) {
    return
  }
  try {
    await client.value.updateOpportunity(oppDetail.opportunity.id, { probability: value })
    showToast('赢率已更新，预测金额同步刷新')
    await openOpportunity(oppDetail.opportunity)
    await loadBoard()
  } catch (error) {
    showToast(`赢率更新失败：${error.message}`)
  }
}

async function closeOpportunity(payload) {
  if (!oppDetail.opportunity) {
    return
  }
  try {
    await client.value.closeOpportunity(oppDetail.opportunity.id, payload)
    showToast(payload.result === 'WON' ? '商机已赢单' : '商机已输单')
    await openOpportunity(oppDetail.opportunity)
    await loadBoard()
  } catch (error) {
    showToast(`赢输判定失败：${error.message}`)
  }
}

async function addCompetitor(body) {
  if (!oppDetail.opportunity) {
    return
  }
  try {
    await client.value.addCompetitor(oppDetail.opportunity.id, body)
    showToast('竞争对手已登记')
    await openOpportunity(oppDetail.opportunity)
    await loadBoard()
  } catch (error) {
    showToast(`登记失败：${error.message}`)
  }
}

watch(() => props.sub, value => {
  if (value === 'leads' && !leads.items.length) {
    loadLeads()
  }
  if (value === 'board' && !board.items.length) {
    loadBoard()
  }
})

watch(() => props.focusId, async value => {
  if (!value) {
    return
  }
  if (!board.items.length) {
    await loadBoard()
  }
  const found = board.items.find(item => item.id === value)
  if (found) {
    await openOpportunity(found)
  }
  emit('focus-consumed')
}, { immediate: true })

onMounted(() => {
  if (props.sub === 'board') {
    loadBoard()
  } else {
    loadLeads()
  }
  loadAccounts()
})
</script>

<template>
  <div>
    <LeadListView
      v-if="sub === 'leads'"
      :items="leads.items"
      :total="leads.total"
      :page="page"
      :size="size"
      :loading="leads.loading"
      :error="leads.error"
      :filters="filters"
      :summary="leads.summary"
      :actions="leadActions"
      :permission-notes="leadPermissionNotes"
      @search="search"
      @reset="reset"
      @page-change="changePage"
      @size-change="changeSize"
      @view="openLead"
      @create="openCreateLead"
      @convert="openConvert"
      @close-lead="openCloseLead"
      @retry="loadLeads"
    />

    <OpportunityBoard
      v-else
      :items="board.items"
      :summary="board.summary"
      :loading="board.loading"
      :error="board.error"
      :actions="opportunityActions"
      :permission-notes="oppPermissionNotes"
      @create="openCreateOpportunity"
      @view="openOpportunity"
      @advance="advanceOpportunity"
      @retry="loadBoard"
    />

    <DrawerShell
      v-if="leadDetail.open"
      :title="leadDetail.lead?.name || '线索详情'"
      :subtitle="leadDetail.lead?.no || ''"
      wide
      @close="leadDetail.open = false"
    >
      <LeadDetail
        :lead="leadDetail.lead"
        :loading="leadDetail.loading"
        :error="leadDetail.error"
        :actions="leadActions.forLead(leadDetail.lead || {})"
        @retry="leadDetail.lead && openLead(leadDetail.lead)"
        @edit="openEditLead"
        @convert="openConvert"
        @close-lead="openCloseLead"
        @open-opportunity="item => { leadDetail.open = false; emit('sub-change', 'board'); openOpportunity(item) }"
      />
    </DrawerShell>

    <DrawerShell
      v-if="oppDetail.open"
      :title="oppDetail.opportunity?.name || '商机详情'"
      :subtitle="`${oppDetail.opportunity?.no || ''} · ${oppDetail.opportunity?.accountName || ''}`"
      wide
      @close="oppDetail.open = false"
    >
      <OpportunityDetail
        :opportunity="oppDetail.opportunity"
        :loading="oppDetail.loading"
        :error="oppDetail.error"
        :actions="opportunityActions.forOpp(oppDetail.opportunity || {})"
        @retry="oppDetail.opportunity && openOpportunity(oppDetail.opportunity)"
        @advance="stage => advanceOpportunity({ item: oppDetail.opportunity, stage })"
        @update-probability="updateProbability"
        @close-opp="closeOpportunity"
        @add-competitor="addCompetitor"
      />
    </DrawerShell>

    <LeadFormDialog
      v-if="leadForm.open"
      :initial="leadForm.initial"
      :submitting="leadForm.submitting"
      :error="leadForm.error"
      :owners="meta.owners || []"
      @close="leadForm.open = false"
      @submit="submitLead"
    />

    <LeadConvertDialog
      v-if="convertState.open"
      :lead="convertState.lead"
      :submitting="convertState.submitting"
      :error="convertState.error"
      @close="convertState.open = false"
      @submit="submitConvert"
    />

    <OpportunityFormDialog
      v-if="oppForm.open"
      :accounts="accounts"
      :submitting="oppForm.submitting"
      :error="oppForm.error"
      :owners="meta.owners || []"
      @close="oppForm.open = false"
      @submit="submitOpportunity"
    />

    <div v-if="closeState.open" class="crm-drawer-mask" role="presentation" @click.self="closeState.open = false">
      <div class="crm-modal" style="max-width: 460px;" role="dialog" aria-modal="true" aria-label="线索失效">
        <header class="crm-drawer-head">
          <div>
            <h2>标记线索失效</h2>
            <p class="crm-drawer-sub">{{ closeState.lead?.name }}</p>
          </div>
          <button class="crm-close" type="button" aria-label="关闭" @click="closeState.open = false">关闭</button>
        </header>
        <div class="crm-drawer-body">
          <label class="crm-field">
            <span class="crm-field-label">失效原因</span>
            <select v-model="closeState.reason" class="crm-select" aria-label="失效原因">
              <option v-for="item in LOSS_REASONS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <p class="crm-hint">失效线索保留在池中用于来源效果分析，不进入商机预测。</p>
        </div>
        <footer class="crm-drawer-foot">
          <button class="crm-btn" type="button" @click="closeState.open = false">取消</button>
          <button class="crm-btn danger" type="button" @click="submitCloseLead">确认失效</button>
        </footer>
      </div>
    </div>
  </div>
</template>
