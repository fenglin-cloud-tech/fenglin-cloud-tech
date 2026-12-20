<script setup>
import { computed, inject, nextTick, onMounted, ref, watch } from 'vue'
import QueryBuilder from './QueryBuilder.vue'
import ResultPanel from './ResultPanel.vue'
import SavedReportList from './SavedReportList.vue'
import SaveReportDialog from './SaveReportDialog.vue'
import SubscribeDialog from './SubscribeDialog.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { BI_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, reportActionStates } from '../../permissions'
import { downloadTextFile, toCsv, today } from '../../format'

const props = defineProps({
  sub: { type: String, default: 'query' },
  refreshToken: { type: Number, default: 0 },
  autoRun: { type: Boolean, default: false },
  initialDataset: { type: String, default: '' }
})

const emit = defineEmits(['sub-change'])

const { client, permissionSet, showToast, userName } = inject('bi')

const datasets = ref([])
const datasetsLoading = ref(false)
const datasetsError = ref('')
const selectedDatasetId = ref(props.initialDataset || '')

const query = ref({
  dimensions: [],
  measures: [],
  filters: [],
  sorts: [],
  limit: 100
})

const result = ref(null)
const resultLoading = ref(false)
const resultError = ref('')

const reports = ref([])
const reportsLoading = ref(false)
const reportsError = ref('')

const saveOpen = ref(false)
const saveSubmitting = ref(false)
const subscribeOpen = ref(false)
const subscribeSubmitting = ref(false)
const subscribeTarget = ref(null)

const selectedDataset = computed(() =>
  datasets.value.find(item => item.id === selectedDatasetId.value) || null)

const actions = computed(() => reportActionStates({ permissionSet: permissionSet.value }))
const permissionNotes = computed(() => missingPermissionNotes(permissionSet.value, [
  BI_PERMISSIONS.REPORT_WRITE
]))

const exportAction = computed(() => {
  const action = actions.value.export
  if (!result.value?.rows?.length) {
    return { ...action, allowed: false, reason: action.allowed ? '暂无可导出的查询结果' : action.reason }
  }
  return action
})

function defaultQuery(dataset) {
  const dimensions = dataset?.dimensions?.length ? [dataset.dimensions[0].key] : []
  const keys = (dataset?.measures || []).map(item => item.key)
  // 默认呈现「规模 + 毛利」组合，便于快速判断经营质量
  const measures = keys.includes('profit') && keys[0] !== 'profit'
    ? [keys[0], 'profit']
    : keys.slice(0, 2)
  return {
    dimensions,
    measures,
    filters: [],
    sorts: measures.length ? [{ field: measures[0], direction: 'desc' }] : [],
    limit: 100
  }
}

async function ensureDataset(datasetId) {
  const dataset = datasets.value.find(item => item.id === datasetId)
  if (!dataset) {
    return null
  }
  if (!dataset.dimensions?.length || !dataset.measures?.length) {
    try {
      const detail = await client.value.dataset(datasetId)
      dataset.dimensions = detail.dimensions || []
      dataset.measures = detail.measures || []
      dataset.rowCount = detail.rowCount || dataset.rowCount
    } catch {
      // 数据集元信息获取失败时保持列表返回值
    }
  }
  return dataset
}

async function loadDatasets() {
  datasetsLoading.value = true
  datasetsError.value = ''
  try {
    const data = await client.value.datasets()
    datasets.value = data.items || []
    const exists = datasets.value.some(item => item.id === selectedDatasetId.value)
    if (!exists) {
      selectedDatasetId.value = datasets.value[0]?.id || ''
    }
    const dataset = await ensureDataset(selectedDatasetId.value)
    if (!query.value.measures.length && dataset) {
      query.value = defaultQuery(dataset)
    }
    if (props.autoRun && dataset) {
      await runQuery()
    }
  } catch (e) {
    datasetsError.value = e.message || '数据集加载失败'
  } finally {
    datasetsLoading.value = false
  }
}

async function loadReports() {
  reportsLoading.value = true
  reportsError.value = ''
  try {
    const data = await client.value.reports({ page: 1, size: 50 })
    reports.value = data.items || []
  } catch (e) {
    reportsError.value = e.message || '报表列表加载失败'
  } finally {
    reportsLoading.value = false
  }
}

async function handleDatasetChange(id) {
  selectedDatasetId.value = id
  const dataset = await ensureDataset(id)
  query.value = defaultQuery(dataset)
  result.value = null
  resultError.value = ''
}

async function runQuery() {
  if (!query.value.measures.length) {
    showToast('请至少选择一个度量后再运行查询')
    return
  }
  resultLoading.value = true
  resultError.value = ''
  try {
    result.value = await client.value.query({
      datasetId: selectedDatasetId.value,
      ...query.value
    })
  } catch (e) {
    resultError.value = e.message || '查询执行失败'
  } finally {
    resultLoading.value = false
  }
}

function exportCsv(columns, rows, name) {
  if (!actions.value.export.allowed) {
    showToast(actions.value.export.reason)
    return
  }
  if (!rows?.length) {
    showToast('暂无可导出的数据')
    return
  }
  downloadTextFile(`${name || '分析结果'}-${today()}.csv`, toCsv(columns, rows))
  showToast(`已导出 ${rows.length} 行 CSV 明细`)
}

function exportResult() {
  if (!result.value) {
    return
  }
  exportCsv(result.value.columns, result.value.rows, result.value.datasetName)
}

function openSave() {
  if (!actions.value.save.allowed) {
    showToast(actions.value.save.reason)
    return
  }
  if (!query.value.measures.length) {
    showToast('请先完成查询构建再保存报表')
    return
  }
  saveOpen.value = true
}

async function submitSave(payload) {
  saveSubmitting.value = true
  try {
    const report = await client.value.saveReport({
      name: payload.name,
      description: payload.description,
      datasetId: selectedDatasetId.value,
      query: query.value,
      owner: userName || '当前用户'
    })
    saveOpen.value = false
    await loadReports()
    showToast(`报表「${report.name}」已保存，可在已保存报表中订阅或导出`)
  } catch (e) {
    showToast(e.message || '报表保存失败')
  } finally {
    saveSubmitting.value = false
  }
}

async function runSaved(report) {
  await handleDatasetChange(report.datasetId)
  query.value = JSON.parse(JSON.stringify(report.query || defaultQuery(selectedDataset.value)))
  emit('sub-change', 'query')
  await nextTick()
  runQuery()
}

async function exportSaved(report) {
  if (!actions.value.export.allowed) {
    showToast(actions.value.export.reason)
    return
  }
  try {
    const data = await client.value.reportResult(report)
    exportCsv(data.columns, data.rows, report.name)
  } catch (e) {
    showToast(e.message || '报表导出失败')
  }
}

function openSubscribe(report) {
  if (!actions.value.subscribe.allowed) {
    showToast(actions.value.subscribe.reason)
    return
  }
  subscribeTarget.value = report
  subscribeOpen.value = true
}

async function submitSubscribe(payload) {
  if (!subscribeTarget.value) {
    return
  }
  subscribeSubmitting.value = true
  try {
    const subscription = await client.value.subscribeReport(subscribeTarget.value.id, payload)
    const target = reports.value.find(item => item.id === subscribeTarget.value.id)
    if (target) {
      target.subscriptions = [...(target.subscriptions || []), subscription]
    }
    subscribeOpen.value = false
    showToast(`订阅已创建：${subscription.frequency} ${subscription.time} 推送给 ${subscription.recipients}`)
    await loadReports()
  } catch (e) {
    showToast(e.message || '订阅创建失败')
  } finally {
    subscribeSubmitting.value = false
  }
}

watch(() => props.refreshToken, () => {
  if (props.sub === 'reports') {
    loadReports()
  } else if (result.value) {
    runQuery()
  } else {
    loadDatasets()
  }
})

watch(() => props.sub, value => {
  if (value === 'reports' && !reports.value.length) {
    loadReports()
  }
})

onMounted(() => {
  loadDatasets()
  loadReports()
})
</script>

<template>
  <div class="bi-analysis">
    <template v-if="sub === 'query'">
      <div class="bi-analysis-bar bi-panel">
        <div>
          <strong>查询构建</strong>
          <span class="bi-muted">选择字段、设置筛选与排序，运行后可直接保存、导出或订阅。</span>
        </div>
        <button
          class="bi-btn primary small"
          type="button"
          :disabled="!actions.save.allowed"
          :title="actions.save.allowed ? '保存当前查询为报表' : actions.save.reason"
          @click="openSave"
        >
          保存报表
        </button>
      </div>

      <PermissionNote :notes="permissionNotes" title="自助分析操作受限" />

      <StatusState v-if="datasetsLoading" state="loading" title="正在加载数据集…" />
      <StatusState
        v-else-if="datasetsError"
        state="error"
        title="数据集加载失败"
        :description="datasetsError"
        @retry="loadDatasets"
      />
      <StatusState
        v-else-if="!datasets.length"
        state="empty"
        title="暂无可用数据集"
        description="请联系数据管理员为当前租户开通数据集访问权限。"
      />

      <template v-else>
        <QueryBuilder
          :datasets="datasets"
          :dataset="selectedDataset"
          :query="query"
          :running="resultLoading"
          @update:dataset="handleDatasetChange"
          @update:query="query = $event"
          @run="runQuery"
        />
        <ResultPanel
          :result="result"
          :loading="resultLoading"
          :error="resultError"
          :export-action="exportAction"
          :dataset-name="selectedDataset?.name || ''"
          @retry="runQuery"
          @export="exportResult"
        />
      </template>
    </template>

    <SavedReportList
      v-else
      :reports="reports"
      :datasets="datasets"
      :loading="reportsLoading"
      :error="reportsError"
      :actions="actions"
      @run="runSaved"
      @export="exportSaved"
      @subscribe="openSubscribe"
      @retry="loadReports"
    />

    <SaveReportDialog
      :open="saveOpen"
      :submitting="saveSubmitting"
      :default-name="selectedDataset ? `${selectedDataset.name}分析` : ''"
      @close="saveOpen = false"
      @submit="submitSave"
    />

    <SubscribeDialog
      :open="subscribeOpen"
      :submitting="subscribeSubmitting"
      :report="subscribeTarget"
      @close="subscribeOpen = false"
      @submit="submitSubscribe"
    />
  </div>
</template>
