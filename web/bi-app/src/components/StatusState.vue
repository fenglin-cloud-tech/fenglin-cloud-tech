<script setup>
defineProps({
  state: { type: String, default: 'loading' },
  title: { type: String, default: '' },
  description: { type: String, default: '' },
  retryText: { type: String, default: '重新加载' }
})

const emit = defineEmits(['retry'])
</script>

<template>
  <div class="bi-state" :class="`is-${state}`" role="status">
    <template v-if="state === 'loading'">
      <span class="bi-spinner" aria-hidden="true"></span>
      <p class="bi-state-title">{{ title || '正在加载数据…' }}</p>
      <div class="bi-skeleton" style="width: min(360px, 78%);">
        <span></span>
        <span></span>
        <span></span>
      </div>
    </template>
    <template v-else>
      <div class="bi-state-icon" aria-hidden="true">{{ state === 'error' ? '!' : '—' }}</div>
      <p class="bi-state-title">{{ title || (state === 'error' ? '加载失败' : '暂无数据') }}</p>
      <p v-if="description" class="bi-muted bi-state-desc">{{ description }}</p>
      <button v-if="state === 'error'" class="bi-btn" type="button" @click="emit('retry')">
        {{ retryText }}
      </button>
      <slot name="action" />
    </template>
  </div>
</template>
