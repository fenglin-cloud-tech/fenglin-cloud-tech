<script setup>
import { computed } from 'vue'
import { invoiceStatusLabel, statusLabel, statusTone } from '../billing/labels'

const props = defineProps({
  status: { type: String, default: '' },
  kind: { type: String, default: 'default' }
})

const tone = computed(() => statusTone(props.status))
const label = computed(() =>
  props.kind === 'invoice' ? invoiceStatusLabel(props.status) : statusLabel(props.status)
)
</script>

<template>
  <span class="pill" :class="`tone-${tone}`">{{ label }}</span>
</template>
