<script setup>
import { computed } from 'vue'

const props = defineProps({
  values: { type: Array, default: () => [] },
  color: { type: String, default: '#4ee1c1' },
  width: { type: Number, default: 120 },
  height: { type: Number, default: 34 }
})

const points = computed(() => {
  const values = props.values.length ? props.values : [0, 0]
  const max = Math.max(...values)
  const min = Math.min(...values)
  const span = max - min || 1
  return values.map((value, index) => {
    const x = (index / Math.max(1, values.length - 1)) * props.width
    const y = props.height - 3 - ((value - min) / span) * (props.height - 6)
    return `${x.toFixed(1)},${y.toFixed(1)}`
  }).join(' ')
})

const area = computed(() => {
  if (!props.values.length) {
    return ''
  }
  return `0,${props.height} ${points.value} ${props.width},${props.height}`
})
</script>

<template>
  <svg
    class="bi-spark"
    :viewBox="`0 0 ${width} ${height}`"
    :width="width"
    :height="height"
    role="img"
    aria-label="趋势迷你图"
  >
    <polygon :points="area" :fill="color" opacity="0.12" />
    <polyline :points="points" fill="none" :stroke="color" stroke-width="1.6" stroke-linejoin="round" stroke-linecap="round" />
  </svg>
</template>
