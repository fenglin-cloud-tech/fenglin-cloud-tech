<script setup>
import { computed } from 'vue'

const props = defineProps({
  page: { type: Number, default: 1 },
  size: { type: Number, default: 20 },
  total: { type: Number, default: 0 },
  pages: { type: Number, default: 1 }
})

const emit = defineEmits(['change'])

const rangeText = computed(() => {
  if (!props.total) {
    return '0 条'
  }
  const start = (props.page - 1) * props.size + 1
  const end = Math.min(props.total, props.page * props.size)
  return `${start}-${end} / ${props.total} 条`
})
</script>

<template>
  <div class="edu-pager">
    <span class="edu-pager-info">{{ rangeText }}</span>
    <div class="edu-pager-actions">
      <button class="edu-btn is-ghost is-small" type="button" :disabled="page <= 1" @click="emit('change', page - 1)">
        上一页
      </button>
      <span class="edu-pager-page">{{ page }} / {{ pages }}</span>
      <button class="edu-btn is-ghost is-small" type="button" :disabled="page >= pages" @click="emit('change', page + 1)">
        下一页
      </button>
    </div>
  </div>
</template>
