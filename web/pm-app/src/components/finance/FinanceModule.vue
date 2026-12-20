<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import CostView from './CostView.vue'
import RevenueView from './RevenueView.vue'
import BillingView from './BillingView.vue'
import ProfitView from './ProfitView.vue'
import { PM_PERMISSIONS } from '../../constants'

const props = defineProps({
  sub: { type: String, default: 'cost' },
  meta: { type: Object, default: () => ({}) },
  permissionSet: { type: Object, required: true },
  projectOptions: { type: Array, default: () => [] },
  initialProjectId: { type: String, default: '' }
})

const emit = defineEmits(['select-project'])

const { client, showToast } = inject('pm')

const activeProjectId = ref('')
const finance = reactive({ data: null, loading: false, error: '' })
const costs = reactive({ items: [], loading: false, error: '' })
const revenues = reactive({ items: [], loading: false, error: '' })
const billing = reactive({ items: [], loading: false, error: '' })
const milestones = ref([])
const saving = reactive({ cost: false, revenue: false, billing: false })

const activeProject = computed(() => props.projectOptions.find(item => item.id === activeProjectId.value) || null)
const canCostWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.COST_WRITE))
const canRevenueWrite = computed(() => props.permissionSet.has(PM_PERMISSIONS.REVENUE_WRITE))

function ensureSelection() {
  if (activeProjectId.value) {
    return activeProjectId.value
  }
  const preferred = props.projectOptions.find(item => item.status === 'ACTIVE') || props.projectOptions[0]
  activeProjectId.value = props.initialProjectId || preferred?.id || ''
  return activeProjectId.value
}

function selectProject(id) {
  activeProjectId.value = id
  emit('select-project', id)
}

async function loadFinance() {
  if (!activeProjectId.value) {
    return
  }
  finance.loading = true
  finance.error = ''
  try {
    finance.data = await client.value.finance(activeProjectId.value)
  } catch (error) {
    finance.error = error.message
    finance.data = null
  } finally {
    finance.loading = false
  }
}

async function loadCosts() {
  if (!activeProjectId.value) {
    return
  }
  costs.loading = true
  costs.error = ''
  try {
    costs.items = await client.value.costs(activeProjectId.value)
  } catch (error) {
    costs.error = error.message
    costs.items = []
  } finally {
    costs.loading = false
  }
}

async function loadRevenues() {
  if (!activeProjectId.value) {
    return
  }
  revenues.loading = true
  revenues.error = ''
  try {
    revenues.items = await client.value.revenues(activeProjectId.value)
  } catch (error) {
    revenues.error = error.message
    revenues.items = []
  } finally {
    revenues.loading = false
  }
}

async function loadBilling() {
  if (!activeProjectId.value) {
    return
  }
  billing.loading = true
  billing.error = ''
  try {
    billing.items = await client.value.billingPlans(activeProjectId.value)
  } catch (error) {
    billing.error = error.message
    billing.items = []
  } finally {
    billing.loading = false
  }
}

async function loadMilestones() {
  if (!activeProjectId.value) {
    return
  }
  try {
    const project = await client.value.project(activeProjectId.value)
    milestones.value = project.milestones || []
  } catch {
    milestones.value = []
  }
}

async function loadSub() {
  ensureSelection()
  if (!activeProjectId.value) {
    return
  }
  if (props.sub === 'cost') {
    await Promise.all([loadCosts(), loadFinance()])
  } else if (props.sub === 'revenue') {
    await Promise.all([loadRevenues(), loadFinance(), loadMilestones()])
  } else if (props.sub === 'billing') {
    await Promise.all([loadBilling(), loadFinance()])
  } else {
    await loadFinance()
  }
}

async function createCost(body) {
  saving.cost = true
  try {
    await client.value.createCost(activeProjectId.value, body)
    showToast('成本已登记并归集到项目')
    await Promise.all([loadCosts(), loadFinance()])
  } catch (error) {
    showToast(`成本登记失败：${error.message}`)
  } finally {
    saving.cost = false
  }
}

async function createRevenue(body) {
  saving.revenue = true
  try {
    await client.value.createRevenue(activeProjectId.value, body)
    showToast('收入已确认')
    await Promise.all([loadRevenues(), loadFinance()])
  } catch (error) {
    showToast(`收入确认失败：${error.message}`)
  } finally {
    saving.revenue = false
  }
}

async function createBilling(body) {
  saving.billing = true
  try {
    await client.value.createBillingPlan(activeProjectId.value, body)
    showToast('开票计划已创建')
    await Promise.all([loadBilling(), loadFinance()])
  } catch (error) {
    showToast(`开票计划创建失败：${error.message}`)
  } finally {
    saving.billing = false
  }
}

async function updateBilling(plan, status) {
  saving.billing = true
  try {
    await client.value.updateBillingPlan(plan.id, { status })
    showToast(status === 'RECEIVED' ? '已确认收款' : '已完成开票')
    await Promise.all([loadBilling(), loadFinance()])
  } catch (error) {
    showToast(`开票计划更新失败：${error.message}`)
  } finally {
    saving.billing = false
  }
}

watch(() => props.sub, () => {
  loadSub()
})

watch(activeProjectId, () => {
  loadSub()
  emit('select-project', activeProjectId.value)
})

// 项目清单异步到达后自动选中首个项目，避免工作台深链进入时停留空态
watch(() => props.projectOptions, list => {
  if (!activeProjectId.value && list.length) {
    loadSub()
  }
})

onMounted(loadSub)
</script>

<template>
  <section>
    <div class="pm-project-picker">
      <label class="pm-field">
        <span class="pm-field-label">当前项目</span>
        <select
          class="pm-select"
          :value="activeProjectId"
          aria-label="财务项目"
          @change="selectProject($event.target.value)"
        >
          <option v-for="item in projectOptions" :key="item.id" :value="item.id">
            {{ item.no }} · {{ item.name }}
          </option>
        </select>
      </label>
      <span v-if="activeProject" class="pm-muted" style="font-size: 11.5px;">
        {{ activeProject.customer || '内部项目' }} · {{ activeProject.manager }} ·
        合同 {{ activeProject.contractAmount ? `¥${Number(activeProject.contractAmount).toLocaleString()}` : '—' }}
      </span>
    </div>

    <CostView
      v-if="sub === 'cost'"
      :project="activeProject"
      :costs="costs.items"
      :finance="finance.data"
      :meta="meta"
      :loading="costs.loading || finance.loading"
      :error="costs.error || finance.error"
      :can-write="canCostWrite"
      :saving="saving.cost"
      :permission-set="permissionSet"
      @retry="loadSub"
      @create="createCost"
    />

    <RevenueView
      v-else-if="sub === 'revenue'"
      :project="activeProject"
      :revenues="revenues.items"
      :milestones="milestones"
      :finance="finance.data"
      :loading="revenues.loading || finance.loading"
      :error="revenues.error || finance.error"
      :can-write="canRevenueWrite"
      :saving="saving.revenue"
      :permission-set="permissionSet"
      @retry="loadSub"
      @create="createRevenue"
    />

    <BillingView
      v-else-if="sub === 'billing'"
      :project="activeProject"
      :plans="billing.items"
      :finance="finance.data"
      :loading="billing.loading || finance.loading"
      :error="billing.error || finance.error"
      :can-write="canRevenueWrite"
      :saving="saving.billing"
      :permission-set="permissionSet"
      @retry="loadSub"
      @update="updateBilling"
      @create="createBilling"
    />

    <ProfitView
      v-else
      :project="activeProject"
      :finance="finance.data"
      :loading="finance.loading"
      :error="finance.error"
      @retry="loadFinance"
    />
  </section>
</template>
