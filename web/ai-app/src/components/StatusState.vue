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
  <div class="ai-state" :class="`is-${state}`" role="status">
    <template v-if="state === 'loading'">
      <span class="ai-spinner" aria-hidden="true"></span>
      <p class="ai-state-title">{{ title || '正在加载数据…' }}</p>
      <div class="ai-skeleton" style="width: min(380px, 80%);">
        <span></span>
        <span></span>
        <span></span>
      </div>
    </template>
    <template v-else>
      <div class="ai-state-icon" aria-hidden="true">{{ state === 'error' ? '!' : '—' }}</div>
      <p class="ai-state-title">{{ title || (state === 'error' ? '加载失败' : '暂无数据') }}</p>
      <p v-if="description" class="ai-muted ai-state-desc">{{ description }}</p>
      <button v-if="state === 'error'" class="ai-btn" type="button" @click="emit('retry')">
        {{ retryText }}
      </button>
      <slot name="action" />
    </template>
  </div>
</template>
