<script setup>
import { computed, inject, onMounted, ref, watch } from 'vue'
import MetricCatalogView from './MetricCatalogView.vue'
import MetricDetailView from './MetricDetailView.vue'
import MetricVersionDialog from './MetricVersionDialog.vue'
import AssetCatalogView from './AssetCatalogView.vue'
import QualityRuleView from './QualityRuleView.vue'
import GlossaryView from './GlossaryView.vue'
import { BI_PERMISSIONS } from '../../constants'
import { metricActionStates, missingPermissionNotes } from '../../permissions'

const props = defineProps({
  sub: { type: String, default: 'metrics' },
  refreshToken: { type: Number, default: 0 },
  initialMetric: { type: String, default: '' }
})

const { client, permissionSet, showToast } = inject('bi')

const selectedMetricId = ref(props.initialMetric || '')
const metric = ref(null)
const loading = ref(false)
const error = ref('')
const versionOpen = ref(false)
const versionSubmitting = ref(false)

const actions = computed(() => metricActionStates({ permissionSet: permissionSet.value }))
const permissionNotes = computed(() => missingPermissionNotes(permissionSet.value, [
  BI_PERMISSIONS.METRIC_WRITE
]))

async function loadDetail(id = selectedMetricId.value) {
  if (!id) {
    return
  }
  loading.value = true
  error.value = ''
  try {
    metric.value = await client.value.metric(id)
  } catch (e) {
    error.value = e.message || '指标详情加载失败'
  } finally {
    loading.value = false
  }
}

function open(item) {
  selectedMetricId.value = item.id
  metric.value = null
  loadDetail(item.id)
}

function back() {
  selectedMetricId.value = ''
  metric.value = null
  error.value = ''
}

function edit() {
  if (!actions.value.edit.allowed) {
    showToast(actions.value.edit.reason)
    return
  }
  versionOpen.value = true
}

/** 口径变更走真实接口 PUT /api/bi/metrics/{id}，由后端递增版本并写版本台账 */
async function submitVersion(payload) {
  if (!metric.value) {
    return
  }
  versionSubmitting.value = true
  try {
    const updated = await client.value.updateMetric(
      metric.value.id,
      client.value.metricRequest(metric.value, payload)
    )
    metric.value = updated
    versionOpen.value = false
    showToast(`指标已更新至 ${updated.version}，版本台账与血缘已同步`)
  } catch (e) {
    showToast(e.message || '指标版本提交失败')
  } finally {
    versionSubmitting.value = false
  }
}

watch(() => props.refreshToken, () => {
  if (props.sub === 'metrics' && selectedMetricId.value) {
    loadDetail()
  }
})

watch(() => props.sub, value => {
  if (value !== 'metrics') {
    selectedMetricId.value = ''
    metric.value = null
  }
})

onMounted(() => {
  if (selectedMetricId.value) {
    loadDetail()
  }
})
</script>

<template>
  <div class="bi-metric">
    <template v-if="sub === 'metrics'">
      <MetricDetailView
        v-if="selectedMetricId"
        :metric="metric"
        :loading="loading"
        :error="error"
        :actions="actions"
        :permission-notes="permissionNotes"
        @back="back"
        @edit="edit"
        @retry="loadDetail()"
      />
      <MetricCatalogView v-else :refresh-token="refreshToken" @open="open" />
    </template>

    <AssetCatalogView v-else-if="sub === 'assets'" :refresh-token="refreshToken" />
    <QualityRuleView v-else-if="sub === 'quality'" :refresh-token="refreshToken" />
    <GlossaryView v-else :refresh-token="refreshToken" />

    <MetricVersionDialog
      :open="versionOpen"
      :submitting="versionSubmitting"
      :metric="metric"
      @close="versionOpen = false"
      @submit="submitVersion"
    />
  </div>
</template>
