<script setup>
import StatusState from '../StatusState.vue'
import { REPORT_FREQUENCIES, REPORT_FORMATS } from '../../constants'
import { formatDateTime } from '../../format'

const props = defineProps({
  reports: { type: Array, default: () => [] },
  datasets: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['run', 'export', 'subscribe', 'retry'])

function fieldLabel(report, key) {
  const dataset = props.datasets.find(item => item.id === report.datasetId)
  const field = [...(dataset?.dimensions || []), ...(dataset?.measures || [])]
    .find(item => item.key === key)
  return field?.label || key
}

function frequencyLabel(value) {
  return REPORT_FREQUENCIES.find(item => item.value === value)?.label || value
}

function formatLabel(value) {
  return REPORT_FORMATS.find(item => item.value === value)?.label || value
}
</script>

<template>
  <section class="bi-report-list">
    <StatusState v-if="loading" state="loading" title="正在加载已保存报表…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="报表列表加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!reports.length"
      state="empty"
      title="还没有保存的报表"
      description="在「查询构建」页签完成分析后，点击「保存报表」即可沉淀为可复用报表。"
    />

    <div v-else class="bi-report-grid">
      <article v-for="(report, index) in reports" :key="report.id" class="bi-panel bi-report-card" :style="{ animationDelay: `${index * 45}ms` }">
        <header class="bi-report-head">
          <div>
            <h3>{{ report.name }}</h3>
            <p>{{ report.description || '未填写报表说明' }}</p>
          </div>
          <span class="bi-badge is-quiet">{{ report.datasetName }}</span>
        </header>

        <div class="bi-report-meta">
          <span>负责人 {{ report.owner }}</span>
          <span>更新 {{ formatDateTime(report.updatedAt) }}</span>
          <span>{{ report.subscriptions?.length || 0 }} 个订阅</span>
        </div>

        <div class="bi-report-query">
          <div>
            <span class="bi-report-query-label">维度</span>
            <span v-for="key in report.query?.dimensions || []" :key="key" class="bi-tag">{{ fieldLabel(report, key) }}</span>
            <span v-if="!report.query?.dimensions?.length" class="bi-muted">无</span>
          </div>
          <div>
            <span class="bi-report-query-label">度量</span>
            <span v-for="key in report.query?.measures || []" :key="key" class="bi-tag is-strong">{{ fieldLabel(report, key) }}</span>
            <span v-if="!report.query?.measures?.length" class="bi-muted">无</span>
          </div>
          <div>
            <span class="bi-report-query-label">筛选</span>
            <span class="bi-muted">{{ report.query?.filters?.length || 0 }} 个条件 · 返回 {{ report.query?.limit || 100 }} 行</span>
          </div>
        </div>

        <ul v-if="report.subscriptions?.length" class="bi-subscription-list">
          <li v-for="subscription in report.subscriptions" :key="subscription.id">
            <span class="bi-badge is-ok">{{ frequencyLabel(subscription.frequency) }} {{ subscription.time }}</span>
            <span>{{ subscription.recipients }}</span>
            <span class="bi-muted">{{ formatLabel(subscription.format) }}</span>
          </li>
        </ul>

        <footer class="bi-report-actions">
          <button class="bi-btn small primary" type="button" @click="emit('run', report)">运行查询</button>
          <button
            class="bi-btn small"
            type="button"
            :disabled="!actions.export?.allowed"
            :title="actions.export?.allowed ? '导出报表结果为 CSV' : actions.export?.reason"
            @click="emit('export', report)"
          >
            导出 CSV
          </button>
          <button
            class="bi-btn small"
            type="button"
            :disabled="!actions.subscribe?.allowed"
            :title="actions.subscribe?.allowed ? '配置定时推送' : actions.subscribe?.reason"
            @click="emit('subscribe', report)"
          >
            订阅定时报表
          </button>
        </footer>
      </article>
    </div>
  </section>
</template>
