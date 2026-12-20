<script setup>
import { computed } from 'vue'
import { statusLabel, statusTone } from '../constants'

const props = defineProps({
  status: { type: String, default: '' },
  label: { type: String, default: '' },
  tone: { type: String, default: '' },
  dot: { type: Boolean, default: true }
})

const text = computed(() => props.label || statusLabel(props.status))
const tone = computed(() => props.tone || statusTone(props.status))
</script>

<template>
  <span class="edu-pill" :class="`is-${tone}`">
    <span v-if="dot" class="edu-pill-dot" aria-hidden="true"></span>
    {{ text }}
  </span>
</template>
