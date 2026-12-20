<script setup>
import { computed } from 'vue'
import Sparkline from './charts/Sparkline.vue'
import { formatDelta, formatMetricValue } from '../format'

const props = defineProps({
  kpi: { type: Object, required: true },
  index: { type: Number, default: 0 }
})

const tone = computed(() => (props.kpi.status === 'risk' ? 'danger' : props.kpi.status === 'up' ? 'ok' : 'warn'))
const accent = computed(() => ({
  ok: '#4ee1c1',
  warn: '#f5b45c',
  danger: '#f0709a'
}[tone.value]))

const completion = computed(() => {
  if (!props.kpi.target) {
    return null
  }
  const rate = (Number(props.kpi.value) / Number(props.kpi.target)) * 100
  return Math.max(0, Math.min(160, Number(rate.toFixed(1))))
})
</script>

<template>
  <article class="bi-kpi" :class="`is-${tone}`" :style="{ '--kpi-accent': accent }">
    <header class="bi-kpi-head">
      <span class="bi-kpi-label">{{ kpi.label }}</span>
      <span class="bi-kpi-index">{{ String(index + 1).padStart(2, '0') }}</span>
    </header>

    <div class="bi-kpi-value bi-num">{{ formatMetricValue(kpi.value, kpi.format) }}</div>

    <div class="bi-kpi-meta">
      <span class="bi-delta" :class="`is-${tone}`">{{ formatDelta(kpi.delta) }}</span>
      <span class="bi-kpi-hint">{{ kpi.hint }}</span>
    </div>

    <div class="bi-kpi-foot">
      <div v-if="completion !== null" class="bi-kpi-progress">
        <div class="bi-kpi-progress-head">
          <span>目标完成</span>
          <strong class="bi-num">{{ completion }}%</strong>
        </div>
        <div class="bi-kpi-track" aria-hidden="true">
          <span :style="{ width: `${Math.min(100, completion)}%`, background: accent }"></span>
        </div>
      </div>
      <Sparkline :values="kpi.trend" :color="accent" :width="96" :height="30" />
    </div>
  </article>
</template>
