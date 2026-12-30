<script setup>
defineProps({
  label: { type: String, default: '' },
  tone: { type: String, default: 'gray' }
})
</script>

<template>
  <span class="pay-badge" :class="tone">{{ label }}</span>
</template>
