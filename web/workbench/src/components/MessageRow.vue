<script setup>
import { computed } from 'vue'
import { messageCategoryLabel } from '../constants'
import { formatDateTime } from '../format'

const props = defineProps({
  message: { type: Object, required: true },
  expanded: { type: Boolean, default: false }
})

const emit = defineEmits(['open', 'archive'])

const categoryTone = computed(() => ({
  APPROVAL: 'warn',
  SYSTEM: 'info',
  ANNOUNCEMENT: 'ok',
  SECURITY: 'danger'
}[props.message.category] || 'gray'))
</script>

<template>
  <article class="message-row" :class="{ unread: !message.read, expanded }">
    <button type="button" class="message-hit" @click="emit('open', message)">
      <span class="message-state" :class="{ on: !message.read }" aria-hidden="true"></span>
      <div class="message-body">
        <div class="message-titleline">
          <span class="tag" :class="`tone-${categoryTone}`">{{ messageCategoryLabel(message.category) }}</span>
          <span class="message-title">{{ message.title }}</span>
          <span v-if="!message.read" class="tag soft">未读</span>
        </div>
        <p class="message-text" :class="{ clamp: !expanded }">{{ message.body }}</p>
        <div class="message-meta">
          <span class="muted">{{ formatDateTime(message.createdAt) }}</span>
          <span class="message-more">{{ expanded ? '收起' : '查看详情' }}</span>
        </div>
      </div>
    </button>
    <div v-if="expanded" class="msg-actions">
      <button class="btn small" type="button" @click="emit('archive', message)">
        {{ message.archived ? '取消归档' : '归档' }}
      </button>
      <span v-if="message.readAt" class="muted">已读于 {{ formatDateTime(message.readAt) }}</span>
    </div>
  </article>
</template>
