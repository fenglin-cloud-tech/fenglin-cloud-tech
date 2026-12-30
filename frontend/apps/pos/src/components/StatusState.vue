<script setup>
defineProps({
  state: { type: String, default: 'empty' },
  title: { type: String, default: '' },
  description: { type: String, default: '' }
})

const emit = defineEmits(['retry'])
</script>

<template>
  <div class="pos-state" :class="state">
    <div class="pos-state-icon" aria-hidden="true">
      <span v-if="state === 'loading'" class="pos-spinner"></span>
      <span v-else-if="state === 'error'">!</span>
      <span v-else>空</span>
    </div>
    <strong class="pos-state-title">
      {{ title || (state === 'loading' ? '正在加载…' : state === 'error' ? '加载失败' : '暂无数据') }}
    </strong>
    <p v-if="description" class="pos-state-desc">{{ description }}</p>
    <button v-if="state === 'error'" class="pos-btn" type="button" @click="emit('retry')">重试</button>
    <slot />
  </div>
</template>
