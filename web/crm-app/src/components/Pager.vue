<script setup>
import { computed } from 'vue'
import { pageSizeText } from '../format'

const props = defineProps({
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  sizes: { type: Array, default: () => [10, 20, 50] }
})

const emit = defineEmits(['change', 'size-change'])

const pageCount = computed(() => Math.max(1, Math.ceil(props.total / Math.max(1, props.size))))
const pages = computed(() => {
  const count = pageCount.value
  if (count <= 7) {
    return Array.from({ length: count }, (_, index) => index + 1)
  }
  const current = props.page
  const values = new Set([1, count, current - 1, current, current + 1])
  const list = [...values].filter(value => value >= 1 && value <= count).sort((a, b) => a - b)
  const result = []
  list.forEach((value, index) => {
    if (index > 0 && value - list[index - 1] > 1) {
      result.push('...')
    }
    result.push(value)
  })
  return result
})

const text = computed(() => pageSizeText(props.total, props.page, props.size))

function go(page) {
  if (page < 1 || page > pageCount.value || page === props.page) {
    return
  }
  emit('change', page)
}
</script>

<template>
  <div class="crm-pager">
    <span>{{ text }}</span>
    <div class="crm-pager-right">
      <label class="crm-pager-size">
        每页
        <select
          class="crm-select"
          :value="size"
          aria-label="每页条数"
          @change="emit('size-change', Number($event.target.value))"
        >
          <option v-for="item in sizes" :key="item" :value="item">{{ item }}</option>
        </select>
      </label>
      <div class="crm-pager-btns">
        <button class="crm-page-btn" type="button" :disabled="page <= 1" @click="go(page - 1)">上一页</button>
        <button
          v-for="(item, index) in pages"
          :key="`${item}-${index}`"
          class="crm-page-btn"
          :class="{ active: item === page, dots: item === '...' }"
          type="button"
          :disabled="item === '...'"
          @click="item !== '...' && go(item)"
        >
          {{ item === '...' ? '…' : item }}
        </button>
        <button class="crm-page-btn" type="button" :disabled="page >= pageCount" @click="go(page + 1)">下一页</button>
      </div>
    </div>
  </div>
</template>
