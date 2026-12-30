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
  <div class="hcm-state" :class="`is-${state}`" role="status">
    <template v-if="state === 'loading'">
      <span class="hcm-spinner" aria-hidden="true"></span>
      <p class="hcm-state-title">{{ title || '正在加载…' }}</p>
    </template>
    <template v-else>
      <div class="hcm-state-icon" aria-hidden="true">{{ state === 'error' ? '!' : '—' }}</div>
      <p class="hcm-state-title">{{ title || (state === 'error' ? '加载失败' : '暂无数据') }}</p>
      <p v-if="description" class="hcm-muted hcm-state-desc">{{ description }}</p>
      <button v-if="state === 'error'" class="hcm-btn" type="button" @click="emit('retry')">
        {{ retryText }}
      </button>
      <slot name="action" />
    </template>
  </div>
</template>
