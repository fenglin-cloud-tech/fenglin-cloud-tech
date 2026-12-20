<script setup>
import { computed } from 'vue'
import { formatCompact } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  format: { type: String, default: 'number' }
})

const max = computed(() => Math.max(1, ...props.items.map(item => Number(item.value) || 0)))

function widthOf(value) {
  return `${Math.max(3, (Number(value) / max.value) * 100)}%`
}

function display(value) {
  return props.format === 'percent' ? `${Number(value).toFixed(1)}%` : formatCompact(value)
}
</script>

<template>
  <div class="bi-barchart" role="img" aria-label="分布条形图">
    <div v-for="(item, index) in items" :key="item.label" class="bi-bar-row">
      <span class="bi-bar-rank bi-num">{{ String(index + 1).padStart(2, '0') }}</span>
      <span class="bi-bar-label" :title="item.label">{{ item.label }}</span>
      <span class="bi-bar-track">
        <span class="bi-bar-fill" :style="{ width: widthOf(item.value) }"></span>
      </span>
      <span class="bi-bar-value bi-num">{{ display(item.value) }}</span>
    </div>
  </div>
</template>
