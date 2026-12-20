<script setup>
import { computed } from 'vue'
import { employeeStatusMeta } from '../constants'

const props = defineProps({
  status: { type: String, default: '' }
})

const meta = computed(() => employeeStatusMeta(props.status))
</script>

<template>
  <span class="hcm-badge" :class="`tone-${meta.tone}`">{{ meta.label }}</span>
</template>
