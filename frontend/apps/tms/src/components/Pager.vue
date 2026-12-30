<script setup>
import { computed } from 'vue'
import { pageSizeText } from '../format'

const props = defineProps({
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 20 }
})
const emit = defineEmits(['change'])

const pages = computed(() => Math.max(1, Math.ceil(props.total / Math.max(1, props.size))))
const numbers = computed(() => {
  const total = pages.value
  const current = props.page
  const result = []
  const start = Math.max(1, Math.min(current - 2, total - 4))
  const end = Math.min(total, start + 4)
  for (let index = start; index <= end; index += 1) {
    result.push(index)
  }
  return result
})

function go(page) {
  if (page < 1 || page > pages.value || page === props.page) {
    return
  }
  emit('change', page)
}
</script>

<template>
  <div class="tms-pager">
    <span class="tms-pager-text">{{ pageSizeText(total, page, size) }}</span>
    <div class="tms-pager-actions">
      <button type="button" :disabled="page <= 1" @click="go(page - 1)">上一页</button>
      <button
        v-for="number in numbers"
        :key="number"
        type="button"
        :class="{ active: number === page }"
        @click="go(number)"
      >{{ number }}</button>
      <button type="button" :disabled="page >= pages" @click="go(page + 1)">下一页</button>
    </div>
  </div>
</template>
