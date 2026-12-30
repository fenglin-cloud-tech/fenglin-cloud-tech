<script setup>
import { computed, inject, onMounted, ref, watch } from 'vue'
import ForecastChart from './ForecastChart.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { AI_PERMISSIONS, FORECAST_METRICS, FORECAST_PERIODS } from '../../constants'
import { forecastActionStates, missingPermissionNotes } from '../../permissions'
import { formatDateTime, formatNumber, formatPercent } from '../../format'

const props = defineProps({
  refreshToken: { type: Number, default: 0 },
  initialMetric: { type: String, default: '' },
  initialDimension: { type: String, default: '' },
  initialModel: { type: String, default: '' }
})

const { client, permissionSet, showToast } = inject('ai')

const metric = ref(
  FORECAST_METRICS.some(item => item.value === props.initialMetric) ? props.initialMetric : 'sales'
)
const dimension = ref(props.initialDimension || 'ALL')
const periods = ref(6)
const modelId = ref(props.initialModel || 'ensemble')

const data = ref(null)
const loading = ref(false)
const error = ref('')
const busy = ref('')

const models = computed(() => data.value?.models || [])
const selectedModel = computed(() =>
  models.value.find(item => item.id === modelId.value) || models.value[0] || null)
const series = computed(() => data.value?.series || [])
const summary = computed(() => data.value?.summary || {})
const backtest = computed(() => data.value?.backtest || { points: [] })
const dimensions = computed(() => data.value?.dimensions || [])
const actions = computed(() => forecastActionStates({ permissionSet: permissionSet.value, busy: busy.value === 'run' }))
const permissionNotes = computed(() =>
  missingPermissionNotes(permissionSet.value, [AI_PERMISSIONS.FORECAST_RUN]))
const lastRun = computed(() => data.value?.run || null)
const hasData = computed(() => series.value.length > 0)

const visiblePoints = computed(() => series.value.map(point => ({
  ...point,
  interval: point.isFuture && point.lower !== null
    ? `${formatNumber(point.lower, 1)} ~ ${formatNumber(point.upper, 1)}`
    : '—',
  actualText: point.actual === null || point.actual === undefined ? '—' : formatNumber(point.actual, 1),
  fittedText: point.fitted === null || point.fitted === undefined ? '—' : formatNumber(point.fitted, 1),
  forecastText: point.forecast === null || point.forecast === undefined ? '—' : formatNumber(point.forecast, 1),
  errorText: point.errorRate === null || point.errorRate === undefined ? '—' : formatPercent(point.errorRate, 2)
})))

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await client.value.forecast({
      metric: metric.value,
      dimension: dimension.value,
      periods: periods.value,
      modelId: modelId.value
    })
    if (data.value?.modelId) {
      modelId.value = data.value.modelId
    }
  } catch (e) {
    error.value = e.message || '预测数据加载失败'
  } finally {
    loading.value = false
  }
}

async function runForecast() {
  if (!actions.value.run.allowed) {
    showToast(actions.value.run.reason)
    return
  }
  busy.value = 'run'
  try {
    const result = await client.value.runForecast({
      metric: metric.value,
      dimension: dimension.value,
      periods: periods.value,
      modelId: modelId.value
    })
    if (result.overview) {
      data.value = result.overview
    } else {
      await load()
    }
    showToast(`已使用「${selectedModel.value?.name || modelId.value}」重算预测，曲线与置信区间已刷新`)
  } catch (e) {
    showToast(e.message || '手动重算失败，请稍后重试')
  } finally {
    busy.value = ''
  }
}

function changeMetric(value) {
  if (metric.value === value) {
    return
  }
  metric.value = value
  dimension.value = 'ALL'
  load()
}

function changeDimension(event) {
  dimension.value = event.target.value
  load()
}

function changePeriods(event) {
  periods.value = Number(event.target.value)
  load()
}

function changeModel(value) {
  if (modelId.value === value) {
    return
  }
  modelId.value = value
  load()
}

function applyRefresh() {
  load()
}

watch(() => props.refreshToken, applyRefresh)

onMounted(load)
</script>

<template>
  <div class="ai-module ai-forecast">
    <section class="ai-toolbar ai-panel">
      <div class="ai-segmented" role="group" aria-label="预测指标">
        <button
          v-for="item in FORECAST_METRICS"
          :key="item.value"
          type="button"
          class="ai-segment"
          :class="{ active: metric === item.value }"
          @click="changeMetric(item.value)"
        >
          {{ item.label }}
        </button>
      </div>

      <label class="ai-field">
        <span>维度</span>
        <select :value="dimension" aria-label="预测维度" @change="changeDimension">
          <option v-for="item in dimensions" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </label>

      <label class="ai-field">
        <span>预测期间</span>
        <select :value="periods" aria-label="预测期间" @change="changePeriods">
          <option v-for="item in FORECAST_PERIODS" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </label>

      <label class="ai-field">
        <span>预测模型</span>
        <select :value="modelId" aria-label="预测模型" @change="changeModel($event.target.value)">
          <option v-for="item in models" :key="item.id" :value="item.id">{{ item.name }}</option>
        </select>
      </label>

      <button
        class="ai-btn primary"
        type="button"
        data-test="forecast-run"
        :disabled="!actions.run.allowed || loading"
        :title="actions.run.allowed ? '使用当前模型重算预测曲线' : actions.run.reason"
        @click="runForecast"
      >
        {{ busy === 'run' ? '重算中…' : '手动重算' }}
      </button>
    </section>

    <p v-if="lastRun" class="ai-run-note">
      <span class="ai-run-badge">LAST RUN</span>
      {{ formatDateTime(lastRun.at) }} · {{ lastRun.by }} · {{ lastRun.modelName }} ·
      耗时 {{ lastRun.durationMs }} ms · {{ lastRun.message }}
    </p>

    <PermissionNote
      v-if="permissionNotes.length"
      :notes="permissionNotes"
      title="当前角色为只读预测视图"
      description="手动重算已禁用，需要权限点："
    />

    <StatusState
      v-if="loading && !hasData"
      state="loading"
      title="正在加载预测序列与模型回测…"
    />
    <StatusState
      v-else-if="error && !hasData"
      state="error"
      title="预测数据加载失败"
      :description="error"
      @retry="applyRefresh"
    />
    <StatusState
      v-else-if="!hasData"
      state="empty"
      title="当前维度没有可用的预测序列"
      description="请切换指标或维度后重试；若持续为空，请确认预测数据集已完成月末结算。"
      @retry="applyRefresh"
    />

    <template v-else>
      <div v-if="error" class="ai-inline-error" role="alert">
        <span>{{ error }}</span>
        <button class="ai-btn small" type="button" @click="applyRefresh">重试</button>
      </div>

      <section class="ai-kpi-strip">
        <article class="ai-kpi ai-panel">
          <span class="ai-kpi-label">下期预测 · {{ summary.nextPeriod }}</span>
          <strong class="ai-kpi-value">{{ formatNumber(summary.forecastValue, 1) }}<em>{{ data.metric.unit }}</em></strong>
          <span class="ai-kpi-note">区间 {{ formatNumber(summary.lower, 1) }}–{{ formatNumber(summary.upper, 1) }} {{ data.metric.unit }}</span>
        </article>
        <article class="ai-kpi ai-panel">
          <span class="ai-kpi-label">同比</span>
          <strong v-if="summary.yoy !== null" class="ai-kpi-value" :class="summary.yoy >= 0 ? 'is-up' : 'is-down'">{{ summary.yoy }}<em>%</em></strong>
          <strong v-else class="ai-kpi-value">—</strong>
          <span class="ai-kpi-note">相对去年同月实际值</span>
        </article>
        <article class="ai-kpi ai-panel">
          <span class="ai-kpi-label">未来 3 期累计</span>
          <strong class="ai-kpi-value">{{ formatNumber(summary.cumulative3, 1) }}<em>{{ data.metric.unit }}</em></strong>
          <span class="ai-kpi-note">按 {{ summary.confidence === null ? '—' : `${summary.confidence}%` }} 置信区间评估</span>
        </article>
        <article class="ai-kpi ai-panel">
          <span class="ai-kpi-label">模型回测准确率</span>
          <strong class="ai-kpi-value">{{ summary.accuracy === null ? '—' : summary.accuracy }}<em v-if="summary.accuracy !== null">%</em></strong>
          <span class="ai-kpi-note">{{ selectedModel?.family }} · MAPE {{ backtest.mape === null ? '—' : `${backtest.mape}%` }}</span>
        </article>
      </section>

      <section class="ai-forecast-grid">
        <article class="ai-panel ai-chart-panel">
          <header class="ai-panel-head">
            <div>
              <h2>实际 vs 预测 · {{ data.metric.label }}</h2>
              <p class="ai-muted">{{ data.dimensionLabel }} · 未来 {{ data.periods }} 个月 · {{ selectedModel?.name }}</p>
            </div>
            <span class="ai-chip">90% 置信区间</span>
          </header>
          <div class="ai-chart-wrap" :class="{ 'is-busy': loading }">
            <ForecastChart :points="series" :height="320" />
            <span v-if="loading" class="ai-chart-loading">正在刷新曲线…</span>
          </div>
        </article>

        <aside class="ai-forecast-side">
          <article class="ai-panel">
            <header class="ai-panel-head">
              <div>
                <h2>模型选择</h2>
                <p class="ai-muted">点击切换模型，回测指标与曲线同步重算</p>
              </div>
            </header>
            <div class="ai-model-list">
              <button
                v-for="model in models"
                :key="model.id"
                class="ai-model"
                :class="{ active: model.id === selectedModel?.id }"
                type="button"
                @click="changeModel(model.id)"
              >
                <span class="ai-model-head">
                  <strong>{{ model.name }}</strong>
                  <em>{{ model.family }}</em>
                </span>
                <span class="ai-model-bar"><i :style="{ width: `${model.accuracy || 0}%` }"></i></span>
                <span class="ai-model-meta">
                  回测准确率 <b>{{ model.accuracy === null ? '—' : `${model.accuracy}%` }}</b>
                  <span class="ai-muted">MAPE {{ model.mape === null ? '—' : `${model.mape}%` }} · RMSE {{ model.rmse === null ? '—' : model.rmse }}</span>
                </span>
              </button>
            </div>
            <p v-if="selectedModel" class="ai-model-desc">{{ selectedModel.description }}</p>
          </article>

          <article class="ai-panel">
            <header class="ai-panel-head">
              <div>
                <h2>回测表现</h2>
                <p class="ai-muted">最近 {{ backtest.samples }} 期滚动回测</p>
              </div>
            </header>
            <div class="ai-stat-row">
              <div><span>MAPE</span><strong>{{ backtest.mape === null ? '—' : `${backtest.mape}%` }}</strong></div>
              <div><span>RMSE</span><strong>{{ backtest.rmse === null ? '—' : backtest.rmse }}</strong></div>
              <div><span>区间覆盖</span><strong>{{ backtest.coverage === null ? '—' : `${backtest.coverage}%` }}</strong></div>
            </div>
            <table class="ai-table ai-backtest-table">
              <thead>
                <tr><th>期间</th><th>实际</th><th>拟合</th><th>误差</th></tr>
              </thead>
              <tbody>
                <tr v-for="row in backtest.points" :key="row.period">
                  <td class="ai-num">{{ row.period }}</td>
                  <td class="ai-num">{{ formatNumber(row.actual, 1) }}</td>
                  <td class="ai-num">{{ formatNumber(row.fitted, 1) }}</td>
                  <td class="ai-num" :class="row.errorRate >= 0 ? 'is-up' : 'is-down'">
                    {{ formatPercent(row.errorRate, 2) }}
                  </td>
                </tr>
              </tbody>
            </table>
          </article>
        </aside>
      </section>

      <section class="ai-panel ai-table-panel">
        <header class="ai-panel-head">
          <div>
            <h2>预测明细</h2>
            <p class="ai-muted">实际、模型拟合、预测值与置信区间；金额单位{{ data.metric.unit }}</p>
          </div>
          <span class="ai-chip">{{ series.length }} 期</span>
        </header>
        <div class="ai-table-scroll">
          <table class="ai-table">
            <thead>
              <tr>
                <th>期间</th>
                <th>类型</th>
                <th>实际</th>
                <th>模型拟合</th>
                <th>预测值</th>
                <th>置信区间</th>
                <th>拟合误差</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in visiblePoints" :key="row.period" :class="{ 'is-future': row.isFuture }">
                <td class="ai-num">{{ row.period }}</td>
                <td>
                  <span class="ai-tag" :class="row.isFuture ? 'is-info' : 'is-soft'">
                    {{ row.isFuture ? '预测' : '实际' }}
                  </span>
                </td>
                <td class="ai-num">{{ row.actualText }}</td>
                <td class="ai-num">{{ row.fittedText }}</td>
                <td class="ai-num">{{ row.forecastText }}</td>
                <td class="ai-num ai-muted">{{ row.interval }}</td>
                <td class="ai-num" :class="row.errorRate >= 0 ? 'is-up' : 'is-down'">{{ row.errorText }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <p class="ai-footnote">
        口径：销售收入按签收或验收确认，含税金额折算为不含税；经营现金流剔除票据贴现与内部往来。
        预测由「{{ selectedModel?.family || '时序模型' }}」算法生成，置信区间基于残差分布估计，仅供经营决策参考。
      </p>
    </template>
  </div>
</template>
