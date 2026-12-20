<script setup>
defineProps({
  label: { type: String, default: '' },
  value: { type: [String, Number], default: '—' },
  hint: { type: String, default: '' },
  tone: { type: String, default: 'ink' },
  suffix: { type: String, default: '' }
})
</script>

<template>
  <article class="edu-stat" :class="`is-${tone}`">
    <span class="edu-stat-label">{{ label }}</span>
    <strong class="edu-stat-value">
      {{ value }}<small v-if="suffix">{{ suffix }}</small>
    </strong>
    <span v-if="hint" class="edu-stat-hint">{{ hint }}</span>
  </article>
</template>
