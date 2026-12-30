<script setup>
import { computed } from 'vue'
import { appInitial } from '../constants'
import { formatRelative } from '../format'

const props = defineProps({
  app: { type: Object, required: true },
  busy: { type: Boolean, default: false },
  compact: { type: Boolean, default: false }
})

const emit = defineEmits(['launch', 'subscribe'])

const subscribed = computed(() => props.app.subscription === 'SUBSCRIBED')
const ready = computed(() => props.app.availability === 'READY' && subscribed.value)
const initial = computed(() => appInitial(props.app))
</script>

<template>
  <article class="app-tile" :class="{ compact, locked: !subscribed }">
    <div class="app-tile-main">
      <div class="app-icon" :data-domain="app.domain">{{ initial }}</div>
      <div class="app-info">
        <div class="app-brand">{{ app.brand }}</div>
        <h3 class="app-name">{{ app.name }}</h3>
        <p class="app-desc">{{ app.description }}</p>
        <div class="app-foot">
          <span v-if="subscribed" class="tag soft">已订阅</span>
          <span v-else class="tag gray">未开通</span>
          <span v-if="app.lastUsedAt" class="muted app-recent">最近使用 {{ formatRelative(app.lastUsedAt) }}</span>
        </div>
      </div>
    </div>
    <div class="app-actions">
      <button
        v-if="ready"
        class="btn primary small"
        type="button"
        :disabled="busy"
        @click="emit('launch', app)"
      >
        打开应用
      </button>
      <button
        v-else-if="subscribed"
        class="btn small"
        type="button"
        disabled
        title="该应用由平台矩阵逐步上线"
      >
        即将上线
      </button>
      <button
        v-else
        class="btn primary small"
        type="button"
        :disabled="busy"
        @click="emit('subscribe', app)"
      >
        {{ busy ? '开通中…' : '订阅开通' }}
      </button>
    </div>
  </article>
</template>
