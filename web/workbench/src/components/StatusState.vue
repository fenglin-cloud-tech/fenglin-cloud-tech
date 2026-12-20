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
  <div class="state-panel" :class="`is-${state}`" role="status">
    <template v-if="state === 'loading'">
      <span class="spinner" aria-hidden="true"></span>
      <p class="state-title">{{ title || '正在加载…' }}</p>
    </template>
    <template v-else>
      <div class="state-icon" aria-hidden="true">{{ state === 'error' ? '!' : '—' }}</div>
      <p class="state-title">{{ title || (state === 'error' ? '加载失败' : '暂无数据') }}</p>
      <p v-if="description" class="muted state-desc">{{ description }}</p>
      <button v-if="state === 'error'" class="btn" type="button" @click="emit('retry')">
        {{ retryText }}
      </button>
      <slot name="action" />
    </template>
  </div>
</template>
