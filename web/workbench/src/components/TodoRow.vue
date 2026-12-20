<script setup>
import { computed } from 'vue'
import { formatAmount, formatDateTime } from '../format'
import { TODO_PRIORITY_META, TODO_STATUS_META, todoTypeLabel } from '../constants'

const props = defineProps({
  todo: { type: Object, required: true },
  active: { type: Boolean, default: false }
})

const emit = defineEmits(['open'])

const statusMeta = computed(() => TODO_STATUS_META[props.todo.status] || TODO_STATUS_META.PENDING)
const priorityMeta = computed(() => TODO_PRIORITY_META[props.todo.priority] || TODO_PRIORITY_META.LOW)
</script>

<template>
  <button
    type="button"
    class="todo-row"
    :class="{ active, unread: todo.unread, resolved: todo.status !== 'PENDING' }"
    @click="emit('open', todo)"
  >
    <span class="todo-flag" :class="`tone-${priorityMeta.tone}`" aria-hidden="true"></span>
    <div class="todo-main">
      <div class="todo-titleline">
        <span v-if="todo.unread" class="unread-dot" aria-label="未读"></span>
        <span class="todo-title">{{ todo.title }}</span>
        <span class="tag" :class="`tone-${statusMeta.tone}`">{{ statusMeta.label }}</span>
      </div>
      <div class="todo-meta">
        <span class="tag soft">{{ todoTypeLabel(todo.type) }}</span>
        <span>{{ todo.sourceApp?.name }}</span>
        <span>{{ todo.applicant }}</span>
        <span v-if="todo.department">{{ todo.department }}</span>
        <span v-if="todo.amount !== null && todo.amount !== undefined" class="todo-amount">
          {{ formatAmount(todo.amount, todo.currency) }}
        </span>
      </div>
    </div>
    <div class="todo-side">
      <span class="tag" :class="`tone-${priorityMeta.tone}`">{{ priorityMeta.label }}</span>
      <span class="muted todo-time">{{ formatDateTime(todo.submittedAt) }}</span>
    </div>
  </button>
</template>
