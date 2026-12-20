<script setup>
import { computed, inject, onMounted, ref, watch } from 'vue'
import DashboardListView from './DashboardListView.vue'
import DashboardDetailView from './DashboardDetailView.vue'
import { BI_PERMISSIONS } from '../../constants'
import { dashboardActionStates, missingPermissionNotes } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'list' },
  refreshToken: { type: Number, default: 0 },
  initialDashboard: { type: String, default: '' }
})

const { client, permissionSet, showToast } = inject('bi')

const view = ref(props.initialDashboard ? 'detail' : 'list')
const selectedId = ref(props.initialDashboard || '')
const keyword = ref('')
const status = ref('ALL')
const domain = ref('ALL')

const dashboards = ref([])
const total = ref(0)
const loading = ref(false)
const error = ref('')

const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')
const busy = ref('')

const actions = computed(() => dashboardActionStates(detail.value, { permissionSet: permissionSet.value }))
const permissionNotes = computed(() => missingPermissionNotes(permissionSet.value, [
  BI_PERMISSIONS.DASHBOARD_WRITE,
  BI_PERMISSIONS.DASHBOARD_PUBLISH
]))

async function loadList() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.dashboards({
      keyword: keyword.value.trim(),
      status: status.value,
      domain: domain.value,
      page: 1,
      size: 50
    })
    dashboards.value = data.items || []
    total.value = data.total || 0
  } catch (e) {
    error.value = e.message || '驾驶舱清单加载失败'
  } finally {
    loading.value = false
  }
}

async function loadDetail(id, filters = {}) {
  if (!id) {
    return
  }
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await client.value.dashboard(id, filters)
  } catch (e) {
    detailError.value = e.message || '驾驶舱加载失败'
  } finally {
    detailLoading.value = false
  }
}

function open(dashboard) {
  selectedId.value = dashboard.id
  view.value = 'detail'
  detail.value = null
  loadDetail(dashboard.id)
}

function back() {
  view.value = 'list'
  detail.value = null
  detailError.value = ''
  loadList()
}

function reset() {
  keyword.value = ''
  status.value = 'ALL'
  domain.value = 'ALL'
  loadList()
}

function changeFilter(key, value) {
  if (key === 'status') {
    status.value = value
    loadList()
  } else if (key === 'domain') {
    domain.value = value
    loadList()
  } else {
    keyword.value = value
  }
}

function applyFilters(filters) {
  loadDetail(selectedId.value, filters)
}

async function refresh() {
  if (!actions.value.refresh.allowed) {
    showToast(actions.value.refresh.reason)
    return
  }
  busy.value = 'refresh'
  try {
    detail.value = await client.value.refreshDashboard(selectedId.value, detail.value?.appliedFilters || {})
    showToast('驾驶舱数据已刷新，KPI 与图表同步更新')
  } catch (e) {
    showToast(e.message || '刷新失败，请稍后重试')
  } finally {
    busy.value = ''
  }
}

async function publish() {
  if (!actions.value.publish.allowed) {
    showToast(actions.value.publish.reason)
    return
  }
  busy.value = 'publish'
  try {
    await client.value.publishDashboard(selectedId.value)
    showToast('驾驶舱已发布，订阅该看板的成员将收到更新通知')
    await loadDetail(selectedId.value, detail.value?.appliedFilters || {})
    const target = dashboards.value.find(item => item.id === selectedId.value)
    if (target) {
      target.status = 'PUBLISHED'
    }
  } catch (e) {
    showToast(e.message || '发布失败，请稍后重试')
  } finally {
    busy.value = ''
  }
}

watch(() => props.refreshToken, () => {
  if (view.value === 'detail' && selectedId.value) {
    loadDetail(selectedId.value, detail.value?.appliedFilters || {})
  } else {
    loadList()
  }
})

onMounted(() => {
  if (view.value === 'detail') {
    loadDetail(selectedId.value)
  } else {
    loadList()
  }
})
</script>

<template>
  <DashboardListView
    v-if="view === 'list'"
    :dashboards="dashboards"
    :loading="loading"
    :error="error"
    :keyword="keyword"
    :status="status"
    :domain="domain"
    :total="total"
    @update:keyword="changeFilter('keyword', $event)"
    @update:status="changeFilter('status', $event)"
    @update:domain="changeFilter('domain', $event)"
    @search="loadList"
    @reset="reset"
    @open="open"
    @retry="loadList"
  />

  <DashboardDetailView
    v-else
    :detail="detail"
    :loading="detailLoading"
    :error="detailError"
    :actions="actions"
    :busy="busy"
    :permission-notes="permissionNotes"
    @back="back"
    @refresh="refresh"
    @publish="publish"
    @apply="applyFilters"
    @retry="loadDetail(selectedId, detail?.appliedFilters || {})"
  />
</template>
