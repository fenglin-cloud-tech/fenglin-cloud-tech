<script setup>
import { onBeforeUnmount, onMounted } from 'vue'

const props = defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  width: { type: String, default: '520px' }
})

const emit = defineEmits(['close'])

function onKeydown(event) {
  if (event.key === 'Escape') {
    emit('close')
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
})
</script>

<template>
  <div class="mom-modal-mask" @click.self="emit('close')">
    <section class="mom-modal" :style="{ maxWidth: width }" role="dialog" aria-modal="true" :aria-label="title">
      <header class="mom-modal-head">
        <div>
          <h2>{{ title }}</h2>
          <p v-if="subtitle" class="mom-muted">{{ subtitle }}</p>
        </div>
        <button class="mom-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>
      <div class="mom-modal-body">
        <slot />
      </div>
      <footer v-if="$slots.footer" class="mom-modal-foot">
        <slot name="footer" />
      </footer>
    </section>
  </div>
</template>
