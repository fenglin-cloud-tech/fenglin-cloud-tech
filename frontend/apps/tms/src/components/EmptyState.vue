<script setup>
defineProps({
  title: { type: String, default: '暂无数据' },
  desc: { type: String, default: '' },
  icon: { type: String, default: '·' }
})
</script>

<template>
  <div class="tms-empty">
    <span class="tms-empty-icon" aria-hidden="true">{{ icon }}</span>
    <strong>{{ title }}</strong>
    <p v-if="desc">{{ desc }}</p>
    <slot />
  </div>
</template>
