<script setup>
defineProps({
  open: { type: Boolean, default: false },
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  width: { type: String, default: '620px' },
  busy: { type: Boolean, default: false },
  confirmText: { type: String, default: '确认提交' },
  cancelText: { type: String, default: '取消' },
  confirmDisabled: { type: Boolean, default: false },
  hideFooter: { type: Boolean, default: false }
})

const emit = defineEmits(['close', 'confirm'])
</script>

<template>
  <div v-if="open" class="edu-modal-mask" @click.self="emit('close')">
    <section class="edu-modal" :style="{ width }" role="dialog" aria-modal="true">
      <header class="edu-modal-head">
        <div>
          <span class="edu-modal-kicker">FENGLIN · EDU</span>
          <h2>{{ title }}</h2>
          <p v-if="subtitle">{{ subtitle }}</p>
        </div>
        <button class="edu-modal-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>
      <div class="edu-modal-body">
        <slot />
      </div>
      <footer v-if="!hideFooter" class="edu-modal-foot">
        <slot name="footer">
          <button class="edu-btn is-ghost" type="button" :disabled="busy" @click="emit('close')">
            {{ cancelText }}
          </button>
          <button
            class="edu-btn is-primary"
            type="button"
            :disabled="busy || confirmDisabled"
            @click="emit('confirm')"
          >
            {{ busy ? '处理中…' : confirmText }}
          </button>
        </slot>
      </footer>
    </section>
  </div>
</template>
