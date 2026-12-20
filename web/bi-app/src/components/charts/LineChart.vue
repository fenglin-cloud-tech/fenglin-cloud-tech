<script setup>
import { computed } from 'vue'
import { formatCompact } from '../../format'

const props = defineProps({
  labels: { type: Array, default: () => [] },
  series: { type: Array, default: () => [] },
  height: { type: Number, default: 280 }
})

const WIDTH = 720
const PADDING = { left: 58, right: 20, top: 22, bottom: 34 }

const pointsCount = computed(() => Math.max(1, props.labels.length))

const maxValue = computed(() => {
  const values = props.series.flatMap(item => item.values || [])
  const max = Math.max(1, ...values)
  const magnitude = Math.pow(10, Math.max(0, String(Math.floor(max)).length - 1))
  return Math.ceil(max / magnitude) * magnitude
})

const ticks = computed(() => {
  const max = maxValue.value
  return [0, 0.25, 0.5, 0.75, 1].map(ratio => ({
    ratio,
    value: max * ratio,
    y: PADDING.top + (1 - ratio) * (props.height - PADDING.top - PADDING.bottom)
  }))
})

function xAt(index) {
  const usable = WIDTH - PADDING.left - PADDING.right
  return PADDING.left + (index / Math.max(1, pointsCount.value - 1)) * usable
}

function yAt(value) {
  const usable = props.height - PADDING.top - PADDING.bottom
  return PADDING.top + (1 - Number(value || 0) / maxValue.value) * usable
}

const renderedSeries = computed(() => props.series.map(item => {
  const values = item.values || []
  const points = values.map((value, index) => `${xAt(index).toFixed(1)},${yAt(value).toFixed(1)}`)
  return {
    ...item,
    points: points.join(' '),
    areaPoints: values.length
      ? `${PADDING.left},${props.height - PADDING.bottom} ${points.join(' ')} ${xAt(values.length - 1).toFixed(1)},${props.height - PADDING.bottom}`
      : '',
    dots: values.map((value, index) => ({
      x: xAt(index),
      y: yAt(value),
      value,
      label: props.labels[index] || ''
    }))
  }
}))
</script>

<template>
  <div class="bi-linechart">
    <div class="bi-legend">
      <span v-for="item in series" :key="item.name" class="bi-legend-item">
        <i :style="{ background: item.color }"></i>{{ item.name }}
      </span>
    </div>
    <svg :viewBox="`0 0 ${WIDTH} ${height}`" role="img" aria-label="趋势折线图">
      <g class="bi-grid">
        <line
          v-for="tick in ticks"
          :key="tick.ratio"
          :x1="PADDING.left"
          :x2="WIDTH - PADDING.right"
          :y1="tick.y"
          :y2="tick.y"
        />
      </g>
      <g class="bi-axis">
        <text
          v-for="tick in ticks"
          :key="`label-${tick.ratio}`"
          :x="PADDING.left - 10"
          :y="tick.y + 4"
          text-anchor="end"
        >{{ formatCompact(tick.value) }}</text>
        <text
          v-for="(label, index) in labels"
          :key="label"
          :x="xAt(index)"
          :y="height - 12"
          text-anchor="middle"
        >{{ label }}</text>
      </g>
      <g v-for="item in renderedSeries" :key="item.name">
        <polygon :points="item.areaPoints" :fill="item.color" opacity="0.1" />
        <polyline
          :points="item.points"
          fill="none"
          :stroke="item.color"
          stroke-width="2.2"
          stroke-linejoin="round"
          stroke-linecap="round"
        />
        <circle
          v-for="dot in item.dots"
          :key="`${item.name}-${dot.label}`"
          :cx="dot.x"
          :cy="dot.y"
          r="2.6"
          :fill="dot.value >= 0 ? item.color : '#f0709a'"
        >
          <title>{{ dot.label }} · {{ item.name }}：{{ formatCompact(dot.value) }}</title>
        </circle>
      </g>
    </svg>
  </div>
</template>
