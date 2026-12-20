<script setup>
import { computed } from 'vue'
import { LABELS } from '../constants'

const props = defineProps({
  value: { type: String, default: '' },
  kind: { type: String, default: '' },
  label: { type: String, default: '' }
})

const meta = computed(() => {
  const map = LABELS[props.kind]
  return map ? map[props.value] : null
})

const text = computed(() => props.label || meta.value?.label || props.value || '—')
const tone = computed(() => meta.value?.tone || 'gray')
</script>

<template>
  <span class="cln-tag" :class="tone">{{ text }}</span>
</template>
