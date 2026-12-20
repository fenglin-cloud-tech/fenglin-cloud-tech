<script setup>
import { onBeforeUnmount, onMounted } from 'vue'

const props = defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  width: { type: String, default: '760px' },
  busy: { type: Boolean, default: false }
})
const emit = defineEmits(['close'])

function onKey(event) {
  if (event.key === 'Escape' && !props.busy) {
    emit('close')
  }
}

onMounted(() => document.addEventListener('keydown', onKey))
onBeforeUnmount(() => document.removeEventListener('keydown', onKey))
</script>

<template>
  <div class="tms-modal-mask" role="presentation" @mousedown.self="!busy && emit('close')">
    <section class="tms-modal" :style="{ width }" role="dialog" aria-modal="true">
      <header class="tms-modal-head">
        <div>
          <h3>{{ title }}</h3>
          <p v-if="subtitle">{{ subtitle }}</p>
        </div>
        <button class="tms-modal-x" type="button" :disabled="busy" aria-label="关闭" @click="emit('close')">×</button>
      </header>
      <div class="tms-modal-body">
        <slot />
      </div>
      <footer v-if="$slots.footer" class="tms-modal-foot">
        <slot name="footer" />
      </footer>
    </section>
  </div>
</template>
