<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { ABC_CLASSES } from '../../constants'
import { dateText, percent, quantity } from '../../format'

const props = defineProps({
  forecasts: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, filters: {}, selectedId: '' }) },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'page-change', 'size-change', 'select', 'retry'])

const filters = reactive({
  keyword: props.forecasts.filters?.keyword || '',
  abcClass: props.forecasts.filters?.abcClass || 'ALL'
})

const summary = computed(() => props.forecasts.summary || {})
const selected = computed(() =>
  props.forecasts.items.find(item => item.id === props.forecasts.selectedId) || props.forecasts.items[0] || null)

const accuracyRows = computed(() =>
  [...props.forecasts.items].sort((a, b) => Number(a.accuracy) - Number(b.accuracy)).slice(0, 5))

const chart = computed(() => {
  const item = selected.value
  if (!item) {
    return null
  }
  const width = 640
  const height = 190
  const padX = 10
  const padY = 16
  const rows = [
    ...(item.history || []).map(row => ({ period: row.period, qty: Number(row.qty) || 0, kind: 'HISTORY' })),
    ...(item.forecast || []).map(row => ({ period: row.period, qty: Number(row.qty) || 0, kind: 'FORECAST', lower: row.lower, upper: row.upper }))
  ]
  if (!rows.length) {
    return null
  }
  const max = Math.max(...rows.map(row => row.qty), 1) * 1.12
  const step = rows.length > 1 ? (width - padX * 2) / (rows.length - 1) : 0
  const points = rows.map((row, index) => ({
    ...row,
    x: padX + index * step,
    y: height - padY - (row.qty / max) * (height - padY * 2)
  }))
  const historyPoints = points.filter(point => point.kind === 'HISTORY')
  const forecastPoints = points.filter(point => point.kind === 'FORECAST')
  const forecastLine = [historyPoints[historyPoints.length - 1], ...forecastPoints].filter(Boolean)
  const line = list => list.map(point => `${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ')
  const area = forecastLine.length
    ? `M ${forecastLine[0].x.toFixed(1)} ${height - padY} L ${line(forecastLine).split(' ').join(' L ')} L ${forecastLine[forecastLine.length - 1].x.toFixed(1)} ${height - padY} Z`
    : ''
  return {
    width,
    height,
    points,
    historyLine: line(historyPoints),
    forecastLine: line(forecastLine),
    area,
    grid: [0.25, 0.5, 0.75].map(ratio => height - padY - ratio * (height - padY * 2))
  }
})

const accuracyTone = level => (level === 'GOOD' ? 'ok' : level === 'WATCH' ? 'warn' : 'danger')
const accuracyText = level => (level === 'GOOD' ? '达标' : level === 'WATCH' ? '关注' : '偏低')

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.abcClass = 'ALL'
  emit('search', { ...filters })
}
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-5">
      <div class="scm-stat">
        <span class="scm-stat-label">平均预测准确率</span>
        <strong class="scm-stat-value">{{ percent(summary.avgAccuracy) }}</strong>
        <div class="scm-stat-foot"><span>目标 ≥ 90%</span><span class="scm-muted">{{ summary.total || 0 }} 个物料</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">未达标物料</span>
        <strong class="scm-stat-value scm-danger-text">{{ summary.belowTarget || 0 }}</strong>
        <div class="scm-stat-foot"><span>需校准模型参数</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">达标物料</span>
        <strong class="scm-stat-value scm-ok-text">{{ summary.good || 0 }}</strong>
        <div class="scm-stat-foot"><span>准确率 ≥ 92%</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">下期需求合计</span>
        <strong class="scm-stat-value">{{ quantity(summary.nextPeriodQty) }}</strong>
        <div class="scm-stat-foot"><span>按物料单位混合汇总</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">预测口径</span>
        <strong class="scm-stat-value">月度滚动</strong>
        <div class="scm-stat-foot"><span>Holt-Winters / 回归</span><span class="scm-muted">MAPE 评估</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="预测参数与补货动作已按权限收起"
      description="当前角色可查看预测曲线与准确率，以下操作入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="filters.keyword" class="scm-input" type="search" placeholder="物料编码 / 名称 / 仓库" @keyup.enter="search" />
        </label>
        <label class="scm-field">
          <span class="scm-field-label">ABC 分类</span>
          <select v-model="filters.abcClass" class="scm-select">
            <option value="ALL">全部</option>
            <option v-for="item in ABC_CLASSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
        <button class="scm-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="scm-toolbar-right">
        <button class="scm-btn" type="button" @click="emit('retry')">刷新</button>
      </div>
    </div>

    <StatusState v-if="forecasts.loading" state="loading" title="正在加载需求预测…" />
    <StatusState v-else-if="forecasts.error" state="error" title="需求预测加载失败" :description="forecasts.error" @retry="emit('retry')" />
    <StatusState v-else-if="!forecasts.items.length" state="empty" title="暂无预测数据" description="选择其他 ABC 分类，或等待计划模型完成下期测算。" />

    <template v-else>
      <div class="scm-inventory-split">
        <div class="scm-card">
          <div class="scm-card-head">
            <div>
              <h3>{{ selected.materialName }} · 需求曲线</h3>
              <span class="scm-head-note">
                {{ selected.materialCode }} · {{ selected.warehouseName }} · 更新 {{ dateText(selected.updatedAt) }}
              </span>
            </div>
            <StatusBadge kind="forecastMethod" :value="selected.method" />
          </div>
          <div class="scm-card-body">
            <div v-if="!chart" class="scm-empty-inline">该物料暂无历史与预测序列。</div>
            <div v-else class="scm-forecast-chart">
              <svg :viewBox="`0 0 ${chart.width} ${chart.height}`" role="img" aria-label="需求预测曲线">
                <line
                  v-for="(y, index) in chart.grid"
                  :key="index"
                  :x1="10"
                  :x2="chart.width - 10"
                  :y1="y"
                  :y2="y"
                  class="scm-chart-grid"
                />
                <path v-if="chart.area" :d="chart.area" class="scm-chart-area" />
                <polyline :points="chart.historyLine" class="scm-chart-line is-history" />
                <polyline :points="chart.forecastLine" class="scm-chart-line is-forecast" />
                <g v-for="point in chart.points" :key="point.period">
                  <circle :cx="point.x" :cy="point.y" :r="point.kind === 'FORECAST' ? 3.2 : 2.4" :class="point.kind === 'FORECAST' ? 'scm-chart-dot is-forecast' : 'scm-chart-dot'" />
                  <title>{{ point.period }} · {{ point.qty }}</title>
                </g>
              </svg>
              <div class="scm-chart-axis">
                <span v-for="point in chart.points" :key="`axis-${point.period}`">{{ point.period.slice(5) }}</span>
              </div>
            </div>
            <div class="scm-chart-legend">
              <span><i class="scm-chart-key is-history"></i>实际需求</span>
              <span><i class="scm-chart-key is-forecast"></i>预测需求</span>
              <span class="scm-muted">单位：{{ selected.unit }}</span>
              <span class="scm-muted">下期预测 {{ quantity(selected.nextQty) }} · 区间 {{ quantity(selected.forecast?.[0]?.lower) }} ~ {{ quantity(selected.forecast?.[0]?.upper) }}</span>
            </div>
          </div>
        </div>

        <div class="scm-card">
          <div class="scm-card-head">
            <h3>准确率排行</h3>
            <span class="scm-head-note">由低到高，优先校准</span>
          </div>
          <div class="scm-card-body" style="padding: 0;">
            <table class="scm-mini-table">
              <thead>
                <tr>
                  <th>物料</th>
                  <th class="scm-cell-amount">准确率</th>
                  <th>评价</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in accuracyRows" :key="item.id" @click="emit('select', item.id)">
                  <td>
                    <div class="scm-cell-main">
                      <strong>{{ item.materialName }}</strong>
                      <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }}</span>
                    </div>
                  </td>
                  <td class="scm-cell-amount">
                    <div class="scm-progress-row">
                      <div class="scm-progress"><i :style="{ width: `${Math.min(100, Number(item.accuracy || 0) * 100)}%` }"></i></div>
                      <span class="scm-num">{{ percent(item.accuracy) }}</span>
                    </div>
                  </td>
                  <td><span class="scm-badge" :class="accuracyTone(item.accuracyLevel)">{{ accuracyText(item.accuracyLevel) }}</span></td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <div class="scm-table-wrap" style="margin-top: 14px;">
        <table class="scm-table">
          <thead>
            <tr>
              <th>物料</th>
              <th>仓库</th>
              <th>ABC</th>
              <th>预测方法</th>
              <th class="scm-cell-amount">历史均值</th>
              <th class="scm-cell-amount">下期预测</th>
              <th class="scm-cell-amount">未来 3 期</th>
              <th class="scm-cell-amount">准确率</th>
              <th class="scm-cell-amount">偏差</th>
              <th>趋势</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in forecasts.items"
              :key="item.id"
              :class="{ 'is-selected': selected?.id === item.id }"
              @click="emit('select', item.id)"
            >
              <td>
                <div class="scm-cell-main">
                  <strong>{{ item.materialName }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }} · {{ item.unit }}</span>
                </div>
              </td>
              <td>{{ item.warehouseName }}</td>
              <td>{{ item.abcClass }}</td>
              <td><StatusBadge kind="forecastMethod" :value="item.method" /></td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.historyAvg) }}</td>
              <td class="scm-cell-amount scm-num"><strong>{{ quantity(item.nextQty) }}</strong></td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.totalForecast) }}</td>
              <td class="scm-cell-amount">
                <div class="scm-progress-row">
                  <div class="scm-progress"><i :style="{ width: `${Math.min(100, Number(item.accuracy || 0) * 100)}%` }"></i></div>
                  <span class="scm-num">{{ percent(item.accuracy) }}</span>
                </div>
              </td>
              <td class="scm-cell-amount scm-num" :class="{ 'scm-warn-text': Math.abs(Number(item.bias || 0)) > 0.03 }">{{ percent(item.bias) }}</td>
              <td>
                <span class="scm-badge" :class="item.trend === 'UP' ? 'ok' : item.trend === 'DOWN' ? 'gray' : 'info'">
                  {{ item.trend === 'UP' ? '上升' : item.trend === 'DOWN' ? '下降' : '平稳' }}
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :total="forecasts.total"
        :page="forecasts.page"
        :size="forecasts.size"
        @change="page => emit('page-change', page)"
        @size-change="size => emit('size-change', size)"
      />
    </template>
  </section>
</template>
