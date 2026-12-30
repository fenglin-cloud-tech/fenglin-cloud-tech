<script setup>
defineProps({
  label: { type: String, default: '' },
  tone: { type: String, default: 'gray' }
})
</script>

<template>
  <span class="oac-badge" :class="tone">{{ label }}</span>
</template>
