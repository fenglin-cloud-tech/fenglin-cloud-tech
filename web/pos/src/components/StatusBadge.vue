<script setup>
import { computed } from 'vue'

const props = defineProps({
  status: { type: String, default: '' },
  label: { type: String, default: '' },
  dictionary: { type: Array, default: () => [] },
  tone: { type: String, default: '' }
})

const meta = computed(() =>
  props.dictionary.find(item => item.value === props.status) || { label: props.status, tone: 'gray' })
const toneClass = computed(() => props.tone || meta.value.tone || 'gray')
const text = computed(() => props.label || meta.value.label || props.status || '—')
</script>

<template>
  <span class="pos-badge" :class="toneClass">{{ text }}</span>
</template>
