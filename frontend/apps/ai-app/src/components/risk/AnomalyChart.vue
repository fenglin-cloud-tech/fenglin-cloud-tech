<script setup>
import { computed } from 'vue'
import { formatCompact } from '../../format'

const props = defineProps({
  points: { type: Array, default: () => [] },
  height: { type: Number, default: 260 }
})

const WIDTH = 700
const PADDING = { left: 56, right: 20, top: 22, bottom: 34 }

const values = computed(() => props.points.flatMap(point => [
  point.actual,
  point.expected,
  point.lower,
  point.upper
]).map(Number).filter(value => Number.isFinite(value)))

const bounds = computed(() => {
  if (!values.value.length) {
    return { min: 0, max: 1 }
  }
  const min = Math.min(...values.value)
  const max = Math.max(...values.value)
  const span = Math.max(1, max - min)
  return { min: Math.max(0, min - span * 0.2), max: max + span * 0.16 }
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

function pathOf(key) {
  return props.points
    .map((point, index) => ({ value: point[key], x: xAt(index), y: yAt(point[key]) }))
    .filter(row => Number.isFinite(Number(row.value)))
    .map((row, index) => `${index === 0 ? 'M' : 'L'}${row.x.toFixed(1)},${row.y.toFixed(1)}`)
    .join(' ')
}

const band = computed(() => {
  if (!props.points.length) {
    return ''
  }
  const upper = props.points.map((point, index) => `${xAt(index).toFixed(1)},${yAt(point.upper).toFixed(1)}`)
  const lower = props.points
    .slice()
    .reverse()
    .map((point, index) => `${xAt(props.points.length - 1 - index).toFixed(1)},${yAt(point.lower).toFixed(1)}`)
  return [...upper, ...lower].join(' ')
})

const dots = computed(() => props.points.map((point, index) => ({
  ...point,
  x: xAt(index),
  y: yAt(point.actual)
})))

const labelStep = computed(() => (props.points.length > 10 ? 2 : 1))
</script>

<template>
  <div class="ai-chart">
    <div class="ai-legend">
      <span class="ai-legend-item"><i class="is-actual"></i>实际</span>
      <span class="ai-legend-item"><i class="is-baseline"></i>预期基线</span>
      <span class="ai-legend-item"><i class="is-band"></i>正常区间</span>
    </div>
    <div class="ai-chart-canvas">
      <svg :viewBox="`0 0 ${WIDTH} ${height}`" role="img" aria-label="实际序列与预期基线对比">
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
            v-show="index % labelStep === 0 || index === points.length - 1"
            :key="point.period"
            :x="xAt(index)"
            :y="height - 12"
            text-anchor="middle"
          >{{ point.period }}</text>
        </g>

        <polygon :points="band" class="ai-band is-baseline-band" />
        <path :d="pathOf('expected')" class="ai-line is-baseline" />
        <path :d="pathOf('actual')" class="ai-line is-actual" />

        <circle
          v-for="dot in dots"
          :key="`dot-${dot.period}`"
          :cx="dot.x"
          :cy="dot.y"
          r="3"
          class="ai-dot is-actual"
        >
          <title>{{ dot.period }} 实际 {{ formatCompact(dot.actual) }} / 预期 {{ formatCompact(dot.expected) }}</title>
        </circle>
      </svg>
    </div>
  </div>
</template>
