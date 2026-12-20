<script setup>
import { computed } from 'vue'

const props = defineProps({
  value: { type: String, default: '' },
  dict: { type: Object, default: () => ({}) },
  label: { type: String, default: '' }
})

const meta = computed(() => props.dict[props.value] || { label: props.value || '—', tone: 'muted' })
</script>

<template>
  <span class="tms-badge" :class="`tone-${meta.tone || 'muted'}`">
    <i aria-hidden="true"></i>{{ label || meta.label }}
  </span>
</template>
