<script setup>
import { computed } from 'vue'
import { formatCompact } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  centerLabel: { type: String, default: '合计' }
})

const RADIUS = 54
const CIRCUMFERENCE = 2 * Math.PI * RADIUS

const total = computed(() => props.items.reduce((sum, item) => sum + (Number(item.value) || 0), 0))

const segments = computed(() => {
  const sum = total.value || 1
  let offset = 0
  return props.items.map(item => {
    const ratio = (Number(item.value) || 0) / sum
    const segment = {
      ...item,
      ratio,
      dash: `${Math.max(0, ratio * CIRCUMFERENCE - 3)} ${CIRCUMFERENCE}`,
      offset: -offset
    }
    offset += ratio * CIRCUMFERENCE
    return segment
  })
})

function percentOf(item) {
  return `${((item.ratio || 0) * 100).toFixed(1)}%`
}
</script>

<template>
  <div class="bi-donut-wrap">
    <svg class="bi-donut" viewBox="0 0 160 160" role="img" aria-label="结构环形图">
      <circle cx="80" cy="80" :r="RADIUS" fill="none" stroke="rgba(148,163,184,0.12)" stroke-width="18" />
      <circle
        v-for="item in segments"
        :key="item.label"
        cx="80"
        cy="80"
        :r="RADIUS"
        fill="none"
        :stroke="item.color"
        stroke-width="18"
        :stroke-dasharray="item.dash"
        :stroke-dashoffset="item.offset"
        transform="rotate(-90 80 80)"
        stroke-linecap="butt"
      >
        <title>{{ item.label }}：{{ percentOf(item) }}</title>
      </circle>
      <text x="80" y="74" text-anchor="middle" class="bi-donut-total">{{ centerLabel }}</text>
      <text x="80" y="94" text-anchor="middle" class="bi-donut-value bi-num">{{ formatCompact(total) }}</text>
    </svg>
    <ul class="bi-donut-legend">
      <li v-for="item in segments" :key="item.label">
        <i :style="{ background: item.color }"></i>
        <span class="bi-donut-label">{{ item.label }}</span>
        <span class="bi-donut-ratio bi-num">{{ percentOf(item) }}</span>
      </li>
    </ul>
  </div>
</template>
