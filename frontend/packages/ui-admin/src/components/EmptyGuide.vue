<script setup lang="ts">
withDefaults(defineProps<{
  title: string
  hint?: string
  actionText?: string
  secondaryText?: string
}>(), {
  hint: '',
  actionText: '刷新',
  secondaryText: '',
})

const emit = defineEmits<{
  (event: 'action'): void
  (event: 'secondary'): void
}>()
</script>

<template>
  <el-empty :description="title" :image-size="88">
    <p v-if="hint" class="empty-guide__hint">{{ hint }}</p>
    <div class="empty-guide__actions">
      <el-button v-if="actionText" type="primary" plain @click="emit('action')">{{ actionText }}</el-button>
      <el-button v-if="secondaryText" link @click="emit('secondary')">{{ secondaryText }}</el-button>
    </div>
  </el-empty>
</template>

<style scoped>
.empty-guide__hint {
  max-width: 460px;
  margin: 0 auto 12px;
  color: #8b98ac;
  font-size: 12px;
  line-height: 1.7;
  text-align: center;
}
.empty-guide__actions {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}
</style>
