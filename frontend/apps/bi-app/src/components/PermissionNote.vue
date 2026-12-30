<script setup>
defineProps({
  notes: { type: Array, default: () => [] },
  title: { type: String, default: '当前角色权限受限' },
  description: { type: String, default: '' }
})
</script>

<template>
  <div v-if="notes.length" class="bi-permission-note" role="note">
    <span class="bi-permission-icon" aria-hidden="true">锁</span>
    <div>
      <strong>{{ title }}</strong>
      <p>
        {{ description || '以下入口已按权限隐藏或禁用：' }}
        <span v-for="note in notes" :key="note.permission" class="bi-permission-item">
          {{ note.label }}<code>{{ note.permission }}</code>
        </span>
      </p>
    </div>
  </div>
</template>
