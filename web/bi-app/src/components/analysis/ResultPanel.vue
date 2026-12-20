<script setup>
import { computed, ref } from 'vue'
import StatusState from '../StatusState.vue'
import LineChart from '../charts/LineChart.vue'
import BarChart from '../charts/BarChart.vue'
import DonutChart from '../charts/DonutChart.vue'
import { formatCurrency, formatMetricValue, formatNumber, formatPercent } from '../../format'

const props = defineProps({
  result: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  exportAction: { type: Object, default: () => ({ visible: true, allowed: false, reason: '' }) },
  datasetName: { type: String, default: '' }
})

const emit = defineEmits(['retry', 'export'])

const chartType = ref('bar')
const PALETTE = ['#4ee1c1', '#f5b45c', '#7aa2ff', '#f0709a', '#8b9bb4']

const dimensions = computed(() => (props.result?.columns || []).filter(item => item.type === 'dimension'))
const measures = computed(() => (props.result?.columns || []).filter(item => item.type === 'measure'))
const singleDimension = computed(() => dimensions.value.length === 1)

const labels = computed(() => (props.result?.rows || []).map(row =>
  dimensions.value.map(column => row[column.key]).join(' / ')))

const lineSeries = computed(() => measures.value.map((column, index) => ({
  name: column.label,
  color: PALETTE[index % PALETTE.length],
  values: (props.result?.rows || []).map(row => Number(row[column.key]) || 0)
})))

const firstMeasure = computed(() => measures.value[0] || null)

const barItems = computed(() => (props.result?.rows || []).map((row, index) => ({
  label: labels.value[index] || '—',
  value: Number(row[firstMeasure.value?.key]) || 0
})))

const donutItems = computed(() => {
  const rows = props.result?.rows || []
  if (!rows.length || !firstMeasure.value) {
    return []
  }
  const items = rows.map((row, index) => ({
    label: labels.value[index],
    value: Number(row[firstMeasure.value.key]) || 0,
    color: PALETTE[index % PALETTE.length]
  }))
  if (items.length <= 7) {
    return items.filter(item => item.value > 0)
  }
  const head = items.slice(0, 6)
  const rest = items.slice(6).reduce((sum, item) => sum + item.value, 0)
  return [...head, { label: '其他', value: rest, color: PALETTE[4] }].filter(item => item.value > 0)
})

function display(value, format) {
  if (format === 'currency') {
    return formatCurrency(value)
  }
  if (format === 'percent') {
    return formatPercent(value)
  }
  if (format === 'number') {
    return formatNumber(value)
  }
  return formatMetricValue(value, format)
}

function totalOf(column) {
  return props.result?.totals?.[column.key]
}
</script>

<template>
  <section class="bi-result bi-panel">
    <header class="bi-panel-head">
      <div>
        <h3>查询结果</h3>
        <p v-if="result">
          {{ result.datasetName || datasetName }} · 扫描 <span class="bi-num">{{ formatNumber(result.sourceRows) }}</span> 行
          · 分组 <span class="bi-num">{{ formatNumber(result.groupCount) }}</span> 个
          · 耗时 <span class="bi-num">{{ result.elapsedMs }}</span> ms
        </p>
        <p v-else>选择维度与度量后运行查询</p>
      </div>
      <div class="bi-result-head-actions">
        <div v-if="result && singleDimension" class="bi-segmented" role="group" aria-label="图表类型">
          <button type="button" :class="{ active: chartType === 'bar' }" @click="chartType = 'bar'">条形</button>
          <button type="button" :class="{ active: chartType === 'line' }" @click="chartType = 'line'">折线</button>
          <button type="button" :class="{ active: chartType === 'donut' }" @click="chartType = 'donut'">环形</button>
        </div>
        <button
          class="bi-btn small"
          type="button"
          :disabled="!exportAction.allowed || !result?.rows?.length"
          :title="exportAction.allowed ? '导出当前结果为 CSV' : exportAction.reason"
          @click="emit('export')"
        >
          导出 CSV
        </button>
      </div>
    </header>

    <StatusState v-if="loading" state="loading" title="正在执行查询…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="查询执行失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!result"
      state="empty"
      title="尚未运行查询"
      description="在左侧选择维度与度量，设置筛选和排序后点击「运行查询」。"
    />
    <StatusState
      v-else-if="!result.rows.length"
      state="empty"
      title="当前条件下没有匹配数据"
      description="尝试放宽筛选条件、调整时间范围或减少维度组合。"
    />

    <template v-else>
      <div v-if="singleDimension" class="bi-result-chart">
        <LineChart v-if="chartType === 'line'" :labels="labels" :series="lineSeries" :height="260" />
        <BarChart v-else-if="chartType === 'bar'" :items="barItems" :format="firstMeasure?.format" />
        <DonutChart v-else :items="donutItems" center-label="合计" />
      </div>
      <p v-else class="bi-muted bi-multi-note">
        当前结果包含 {{ dimensions.length }} 个维度，使用表格呈现交叉分析；选择单一维度可切换图表视图。
      </p>

      <div class="bi-table-wrap">
        <table class="bi-table">
          <thead>
            <tr>
              <th v-for="column in result.columns" :key="column.key">
                {{ column.label }}
                <em v-if="column.type === 'measure'" class="bi-th-tag">{{ column.aggregation === 'AVG' ? '平均' : '求和' }}</em>
              </th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(row, index) in result.rows" :key="index">
              <td
                v-for="column in result.columns"
                :key="column.key"
                :class="{ 'bi-num': column.type === 'measure' }"
              >
                {{ column.type === 'measure' ? display(row[column.key], column.format) : (row[column.key] ?? '—') }}
              </td>
            </tr>
          </tbody>
          <tfoot v-if="measures.length">
            <tr>
              <td :colspan="dimensions.length || 1">合计 / 整体</td>
              <td v-for="column in measures" :key="column.key" class="bi-num">
                {{ display(totalOf(column), column.format) }}
              </td>
            </tr>
          </tfoot>
        </table>
      </div>
    </template>
  </section>
</template>
