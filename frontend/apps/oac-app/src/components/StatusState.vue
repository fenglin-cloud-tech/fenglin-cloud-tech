<script setup>
defineProps({
  state: { type: String, default: 'loading' },
  title: { type: String, default: '' },
  description: { type: String, default: '' },
  retryText: { type: String, default: '重新加载' },
  compact: { type: Boolean, default: false }
})

const emit = defineEmits(['retry'])
</script>

<template>
  <div class="oac-state" :class="[`is-${state}`, { 'is-compact': compact }]" role="status">
    <template v-if="state === 'loading'">
      <span class="oac-spinner" aria-hidden="true"></span>
      <p class="oac-state-title">{{ title || '正在加载…' }}</p>
      <div v-if="!compact" class="oac-skeleton" style="width: min(320px, 80%);">
        <span></span>
        <span></span>
      </div>
    </template>
    <template v-else>
      <div class="oac-state-icon" aria-hidden="true">{{ state === 'error' ? '!' : '—' }}</div>
      <p class="oac-state-title">{{ title || (state === 'error' ? '加载失败' : '暂无数据') }}</p>
      <p v-if="description" class="oac-muted oac-state-desc">{{ description }}</p>
      <button v-if="state === 'error'" class="oac-btn" type="button" @click="emit('retry')">
        {{ retryText }}
      </button>
      <slot name="action" />
    </template>
  </div>
</template>
