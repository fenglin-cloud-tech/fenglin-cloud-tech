<script setup>
defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  wide: { type: Boolean, default: false },
  submitText: { type: String, default: '提交' },
  submitting: { type: Boolean, default: false },
  submitDisabled: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])
</script>

<template>
  <div class="eam-overlay" role="dialog" aria-modal="true" :aria-label="title" @click.self="emit('close')">
    <div class="eam-dialog" :class="{ wide }">
      <header class="eam-dialog-head">
        <div>
          <h2>{{ title }}</h2>
          <p v-if="subtitle">{{ subtitle }}</p>
        </div>
        <button class="eam-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="eam-dialog-body">
        <p v-if="error" class="eam-dialog-error" role="alert">{{ error }}</p>
        <slot />
      </div>

      <footer class="eam-dialog-foot">
        <button class="eam-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="eam-btn primary"
          type="button"
          :disabled="submitting || submitDisabled"
          @click="emit('submit')"
        >
          {{ submitting ? '提交中…' : submitText }}
        </button>
      </footer>
    </div>
  </div>
</template>
