<script setup>
defineProps({
  notes: { type: Array, default: () => [] },
  title: { type: String, default: '部分操作已按权限收起' },
  description: { type: String, default: '当前角色可查看页面数据，以下动作已隐藏或禁用：' }
})
</script>

<template>
  <div v-if="notes.length" class="pos-permission-note">
    <span class="pos-permission-icon" aria-hidden="true">权</span>
    <div>
      <strong>{{ title }}</strong>
      <p>{{ description }}</p>
      <div class="pos-tags">
        <span v-for="note in notes" :key="note.permission" class="pos-tag">
          <code>{{ note.permission }}</code> {{ note.label }}
        </span>
      </div>
    </div>
  </div>
</template>
