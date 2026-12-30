<script setup>
import { computed } from 'vue'

const props = defineProps({
  points: { type: Array, default: () => [] },
  minC: { type: Number, default: 0 },
  maxC: { type: Number, default: 8 },
  height: { type: Number, default: 250 }
})

const WIDTH = 720
const PAD = { left: 46, right: 22, top: 22, bottom: 34 }

const chart = computed(() => {
  const points = (props.points || []).filter(point =>
    Number.isFinite(Number(point.temperatureC)) && point.eventTime)
  if (!points.length) {
    return null
  }
  const values = points.map(point => Number(point.temperatureC))
  const low = Math.min(...values, props.minC)
  const high = Math.max(...values, props.maxC)
  const span = Math.max(1, high - low)
  const innerW = WIDTH - PAD.left - PAD.right
  const innerH = props.height - PAD.top - PAD.bottom
  const yOf = value => PAD.top + (1 - (value - low) / span) * innerH
  const xOf = index => PAD.left + (points.length === 1 ? innerW / 2 : (index / (points.length - 1)) * innerW)
  const coords = points.map((point, index) => ({
    x: xOf(index),
    y: yOf(Number(point.temperatureC)),
    value: Number(point.temperatureC),
    isExcursion: Boolean(point.isExcursion),
    eventTime: point.eventTime
  }))
  return {
    coords,
    path: coords.map((point, index) => `${index === 0 ? 'M' : 'L'}${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' '),
    area: `${coords.map((point, index) => `${index === 0 ? 'M' : 'L'}${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ')} L${coords[coords.length - 1].x.toFixed(1)},${props.height - PAD.bottom} L${coords[0].x.toFixed(1)},${props.height - PAD.bottom} Z`,
    bandTop: yOf(props.maxC),
    bandBottom: yOf(props.minC),
    yTicks: [low, low + span / 2, high],
    first: points[0].eventTime.slice(11, 16),
    last: points[points.length - 1].eventTime.slice(11, 16)
  }
})
</script>

<template>
  <div class="tms-chart" :style="{ height: `${height}px` }">
    <svg :viewBox="`0 0 ${WIDTH} ${height}`" preserveAspectRatio="none" role="img" aria-label="温度曲线">
      <template v-if="chart">
        <rect
          :x="PAD.left"
          :y="chart.bandTop"
          :width="WIDTH - PAD.left - PAD.right"
          :height="Math.max(2, chart.bandBottom - chart.bandTop)"
          fill="rgba(28, 122, 108, 0.12)"
        />
        <line
          :x1="PAD.left"
          :x2="WIDTH - PAD.right"
          :y1="chart.bandTop"
          :y2="chart.bandTop"
          stroke="#b45309"
          stroke-width="1.2"
          stroke-dasharray="5 4"
          opacity="0.7"
        />
        <line
          :x1="PAD.left"
          :x2="WIDTH - PAD.right"
          :y1="chart.bandBottom"
          :y2="chart.bandBottom"
          stroke="#b45309"
          stroke-width="1.2"
          stroke-dasharray="5 4"
          opacity="0.7"
        />
        <path :d="chart.area" fill="rgba(28, 122, 108, 0.08)" />
        <path :d="chart.path" fill="none" stroke="#1c7a6c" stroke-width="2.2" stroke-linejoin="round" />
        <circle
          v-for="(point, index) in chart.coords"
          :key="index"
          :cx="point.x"
          :cy="point.y"
          :r="point.isExcursion ? 4.2 : 2.8"
          :fill="point.isExcursion ? '#c13c2d' : '#1c7a6c'"
        >
          <title>{{ point.eventTime }} · {{ point.value }}℃</title>
        </circle>
        <text
          v-for="(tick, index) in chart.yTicks"
          :key="`y-${index}`"
          :x="PAD.left - 10"
          :y="PAD.top + (index === 0 ? (height - PAD.top - PAD.bottom) : index === 2 ? 0 : (height - PAD.top - PAD.bottom) / 2) + 4"
          text-anchor="end"
          fill="#6f847c"
          font-size="10"
        >{{ tick.toFixed(1) }}℃</text>
        <text :x="PAD.left" :y="height - 10" fill="#6f847c" font-size="10">{{ chart.first }}</text>
        <text :x="WIDTH - PAD.right" :y="height - 10" text-anchor="end" fill="#6f847c" font-size="10">{{ chart.last }}</text>
      </template>
      <text v-else x="50%" y="48%" text-anchor="middle" fill="#7b8f88" font-size="13">暂无温度传感器数据</text>
    </svg>
  </div>
</template>
