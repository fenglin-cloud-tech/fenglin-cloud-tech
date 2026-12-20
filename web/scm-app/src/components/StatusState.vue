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
  <div class="scm-state" :class="`is-${state}`" role="status">
    <template v-if="state === 'loading'">
      <span class="scm-spinner" aria-hidden="true"></span>
      <p class="scm-state-title">{{ title || '正在加载…' }}</p>
      <div class="scm-skeleton" style="width: min(320px, 80%);">
        <span></span>
        <span></span>
      </div>
    </template>
    <template v-else>
      <div class="scm-state-icon" aria-hidden="true">{{ state === 'error' ? '!' : '—' }}</div>
      <p class="scm-state-title">{{ title || (state === 'error' ? '加载失败' : '暂无数据') }}</p>
      <p v-if="description" class="scm-muted scm-state-desc">{{ description }}</p>
      <button v-if="state === 'error'" class="scm-btn" type="button" @click="emit('retry')">
        {{ retryText }}
      </button>
      <slot name="action" />
    </template>
  </div>
</template>
