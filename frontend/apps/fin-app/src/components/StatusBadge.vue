<script setup>
defineProps({
  label: { type: String, default: '' },
  tone: { type: String, default: 'gray' },
  outline: { type: Boolean, default: false }
})
</script>

<template>
  <span class="fin-badge" :class="[`tone-${tone}`, { outline }]">{{ label }}</span>
</template>
