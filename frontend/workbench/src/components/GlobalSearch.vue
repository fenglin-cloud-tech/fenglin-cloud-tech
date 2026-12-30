<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { session } from '../store'
import { suggestLimit } from '../search/query'

const router = useRouter()
const root = ref(null)
const input = ref('')
const items = ref([])
const open = ref(false)
const activeIndex = ref(-1)
const loading = ref(false)
let timer = null
let ticket = 0
let suppress = false

watch(input, value => {
  clearTimeout(timer)
  if (suppress) {
    suppress = false
    return
  }
  const keyword = value.trim()
  if (keyword.length < 1) {
    items.value = []
    open.value = false
    activeIndex.value = -1
    return
  }
  timer = setTimeout(() => fetchSuggest(keyword), 250)
})

async function fetchSuggest(keyword) {
  const current = ++ticket
  loading.value = true
  try {
    const data = await api.searchSuggest(session.token, { q: keyword, limit: 8 })
    if (current !== ticket) {
      return
    }
    items.value = suggestLimit(data.items, 8)
    open.value = true
    activeIndex.value = -1
  } catch {
    if (current === ticket) {
      items.value = []
      open.value = false
    }
  } finally {
    if (current === ticket) {
      loading.value = false
    }
  }
}

function submit() {
  const keyword = input.value.trim()
  if (!keyword) {
    return
  }
  clearTimeout(timer)
  ticket += 1
  open.value = false
  activeIndex.value = -1
  router.push({ name: 'search', query: { q: keyword } })
}

function choose(item) {
  clearTimeout(timer)
  ticket += 1
  suppress = true
  input.value = item.text
  submit()
}

function move(step) {
  if (!open.value || !items.value.length) {
    return
  }
  const next = activeIndex.value + step
  if (next < 0) {
    activeIndex.value = items.value.length - 1
  } else if (next >= items.value.length) {
    activeIndex.value = 0
  } else {
    activeIndex.value = next
  }
}

function onKeydown(event) {
  if (event.key === 'ArrowDown') {
    event.preventDefault()
    move(1)
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    move(-1)
  } else if (event.key === 'Enter') {
    if (activeIndex.value >= 0 && items.value[activeIndex.value]) {
      event.preventDefault()
      choose(items.value[activeIndex.value])
    }
  } else if (event.key === 'Escape') {
    open.value = false
    activeIndex.value = -1
  }
}

function onFocus() {
  if (input.value.trim() && items.value.length) {
    open.value = true
  }
}

function onDocumentClick(event) {
  if (root.value && !root.value.contains(event.target)) {
    open.value = false
    activeIndex.value = -1
  }
}

onMounted(() => document.addEventListener('click', onDocumentClick))
onBeforeUnmount(() => {
  clearTimeout(timer)
  document.removeEventListener('click', onDocumentClick)
})
</script>

<template>
  <div ref="root" class="global-search">
    <form class="gs-form" role="search" @submit.prevent="submit">
      <span class="gs-icon" aria-hidden="true">⌕</span>
      <input
        v-model="input"
        type="search"
        class="gs-input"
        placeholder="搜索客户、单据、合同、员工…"
        aria-label="全局搜索"
        autocomplete="off"
        @focus="onFocus"
        @keydown="onKeydown"
      />
      <button class="gs-submit" type="submit" aria-label="执行搜索">搜索</button>
    </form>

    <div v-if="open" class="gs-panel" role="listbox" aria-label="搜索联想">
      <div v-if="loading" class="gs-state">正在联想…</div>
      <div v-else-if="!items.length" class="gs-state">没有匹配的联想词，按 Enter 直接搜索</div>
      <div v-else class="gs-list">
        <button
          v-for="(item, index) in items"
          :key="`${item.type}-${item.text}-${index}`"
          type="button"
          class="gs-item"
          :class="{ active: activeIndex === index }"
          role="option"
          :aria-selected="activeIndex === index"
          @mousedown.prevent="choose(item)"
        >
          <span class="gs-text">{{ item.text }}</span>
          <span v-if="item.type" class="gs-type">{{ item.type }}</span>
          <span v-if="item.count" class="gs-count">{{ item.count }}</span>
        </button>
      </div>
    </div>
  </div>
</template>
