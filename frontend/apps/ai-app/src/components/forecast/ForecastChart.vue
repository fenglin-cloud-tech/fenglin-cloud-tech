<script setup>
import { computed } from 'vue'
import { formatCompact } from '../../format'

const props = defineProps({
  points: { type: Array, default: () => [] },
  height: { type: Number, default: 300 }
})

const WIDTH = 760
const PADDING = { left: 62, right: 24, top: 24, bottom: 38 }

const values = computed(() => props.points.flatMap(point => [
  point.actual,
  point.fitted,
  point.forecast,
  point.lower,
  point.upper
]).filter(value => value !== null && value !== undefined && Number.isFinite(Number(value))))

const bounds = computed(() => {
  if (!values.value.length) {
    return { min: 0, max: 1 }
  }
  const min = Math.min(...values.value)
  const max = Math.max(...values.value)
  const span = Math.max(1, max - min)
  return {
    min: Math.max(0, min - span * 0.16),
    max: max + span * 0.14
  }
})

const ticks = computed(() => {
  const { min, max } = bounds.value
  return [0, 0.25, 0.5, 0.75, 1].map(ratio => {
    const value = min + (max - min) * ratio
    return {
      ratio,
      value,
      y: PADDING.top + (1 - ratio) * (props.height - PADDING.top - PADDING.bottom)
    }
  })
})

function xAt(index) {
  const count = Math.max(1, props.points.length - 1)
  const usable = WIDTH - PADDING.left - PADDING.right
  return PADDING.left + (index / count) * usable
}

function yAt(value) {
  const { min, max } = bounds.value
  const usable = props.height - PADDING.top - PADDING.bottom
  return PADDING.top + (1 - (Number(value) - min) / Math.max(1, max - min)) * usable
}

function linePath(rows) {
  return rows
    .filter(row => row.value !== null && row.value !== undefined && Number.isFinite(Number(row.value)))
    .map((row, index) => `${index === 0 ? 'M' : 'L'}${row.x.toFixed(1)},${row.y.toFixed(1)}`)
    .join(' ')
}

const actualPoints = computed(() => props.points
  .map((point, index) => ({ point, index }))
  .filter(({ point }) => point.actual !== null && point.actual !== undefined)
  .map(({ point, index }) => ({ x: xAt(index), y: yAt(point.actual), value: point.actual, period: point.period })))

const fittedPoints = computed(() => props.points
  .map((point, index) => ({ point, index }))
  .filter(({ point }) => point.fitted !== null && point.fitted !== undefined)
  .map(({ point, index }) => ({ x: xAt(index), y: yAt(point.fitted), value: point.fitted, period: point.period })))

const lastHistory = computed(() => {
  const rows = props.points
    .map((point, index) => ({ point, index }))
    .filter(({ point }) => !point.isFuture)
  return rows[rows.length - 1] || null
})

const forecastPoints = computed(() => {
  const rows = []
  if (lastHistory.value && lastHistory.value.point.actual !== null) {
    rows.push({
      x: xAt(lastHistory.value.index),
      y: yAt(lastHistory.value.point.actual),
      value: lastHistory.value.point.actual,
      period: lastHistory.value.point.period
    })
  }
  props.points.forEach((point, index) => {
    if (point.forecast !== null && point.forecast !== undefined) {
      rows.push({ x: xAt(index), y: yAt(point.forecast), value: point.forecast, period: point.period })
    }
  })
  return rows
})

const bandPoints = computed(() => {
  const rows = props.points
    .map((point, index) => ({ point, index }))
    .filter(({ point }) => point.lower !== null && point.upper !== null)
  if (!rows.length) {
    return ''
  }
  const upper = rows.map(({ point, index }) => `${xAt(index).toFixed(1)},${yAt(point.upper).toFixed(1)}`)
  const lower = rows
    .slice()
    .reverse()
    .map(({ point, index }) => `${xAt(index).toFixed(1)},${yAt(point.lower).toFixed(1)}`)
  return [...upper, ...lower].join(' ')
})

const bandAreaPoints = computed(() => props.points
  .map((point, index) => ({ point, index }))
  .filter(({ point }) => point.lower !== null && point.upper !== null)
  .map(({ point, index }) => ({
    x: xAt(index),
    upper: yAt(point.upper),
    lower: yAt(point.lower),
    period: point.period,
    low: point.lower,
    high: point.upper
  })))

const labelStep = computed(() => {
  const count = props.points.length
  if (count <= 10) {
    return 1
  }
  if (count <= 20) {
    return 2
  }
  return 3
})

function labelVisible(index) {
  return index % labelStep.value === 0 || index === props.points.length - 1
}
</script>

<template>
  <div class="ai-chart">
    <div class="ai-legend">
      <span class="ai-legend-item"><i class="is-actual"></i>实际</span>
      <span class="ai-legend-item"><i class="is-fitted"></i>模型拟合</span>
      <span class="ai-legend-item"><i class="is-forecast"></i>预测</span>
      <span class="ai-legend-item"><i class="is-band"></i>90% 置信区间</span>
    </div>
    <div class="ai-chart-canvas">
      <svg :viewBox="`0 0 ${WIDTH} ${height}`" role="img" aria-label="实际与预测曲线及置信区间">
        <g class="ai-grid">
          <line
            v-for="tick in ticks"
            :key="tick.ratio"
            :x1="PADDING.left"
            :x2="WIDTH - PADDING.right"
            :y1="tick.y"
            :y2="tick.y"
          />
        </g>
        <g class="ai-axis">
          <text
            v-for="tick in ticks"
            :key="`label-${tick.ratio}`"
            :x="PADDING.left - 10"
            :y="tick.y + 4"
            text-anchor="end"
          >{{ formatCompact(tick.value) }}</text>
          <text
            v-for="(point, index) in points"
            v-show="labelVisible(index)"
            :key="point.period"
            :x="xAt(index)"
            :y="height - 12"
            text-anchor="middle"
          >{{ point.label }}</text>
        </g>

        <polygon v-if="bandPoints" :points="bandPoints" class="ai-band" />

        <path :d="linePath(fittedPoints)" class="ai-line is-fitted" />
        <path :d="linePath(actualPoints)" class="ai-line is-actual" />
        <path :d="linePath(forecastPoints)" class="ai-line is-forecast" />

        <g>
          <circle
            v-for="dot in actualPoints"
            :key="`actual-${dot.period}`"
            :cx="dot.x"
            :cy="dot.y"
            r="2.4"
            class="ai-dot is-actual"
          >
            <title>{{ dot.period }} 实际：{{ formatCompact(dot.value) }}</title>
          </circle>
        </g>

        <g>
          <circle
            v-for="dot in forecastPoints.slice(1)"
            :key="`forecast-${dot.period}`"
            :cx="dot.x"
            :cy="dot.y"
            r="2.8"
            class="ai-dot is-forecast"
          >
            <title>{{ dot.period }} 预测：{{ formatCompact(dot.value) }}</title>
          </circle>
        </g>

        <g>
          <rect
            v-for="bar in bandAreaPoints"
            :key="`band-${bar.period}`"
            :x="bar.x - 7"
            :y="bar.upper"
            width="14"
            :height="Math.max(1, bar.lower - bar.upper)"
            class="ai-band-hit"
          >
            <title>{{ bar.period }} 区间：{{ formatCompact(bar.low) }} ~ {{ formatCompact(bar.high) }}</title>
          </rect>
        </g>

        <line
          v-if="lastHistory"
          :x1="xAt(lastHistory.index)"
          :x2="xAt(lastHistory.index)"
          :y1="PADDING.top"
          :y2="height - PADDING.bottom"
          class="ai-now-line"
        />
        <text
          v-if="lastHistory"
          :x="xAt(lastHistory.index) + 6"
          :y="PADDING.top + 10"
          class="ai-now-text"
        >实际截止</text>
      </svg>
    </div>
  </div>
</template>
