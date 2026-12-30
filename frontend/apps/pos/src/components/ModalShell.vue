<script setup>
import { onBeforeUnmount, onMounted } from 'vue'

defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  width: { type: String, default: '560px' }
})

const emit = defineEmits(['close'])

function onKeydown(event) {
  if (event.key === 'Escape') {
    emit('close')
  }
}

onMounted(() => document.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => document.removeEventListener('keydown', onKeydown))
</script>

<template>
  <div class="pos-modal-mask" role="presentation" @click.self="emit('close')">
    <section class="pos-modal" :style="{ width: `min(${width}, 96vw)` }" role="dialog" aria-modal="true">
      <header class="pos-modal-head">
        <div>
          <h2>{{ title }}</h2>
          <p v-if="subtitle" class="pos-modal-sub">{{ subtitle }}</p>
        </div>
        <button class="pos-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>
      <div class="pos-modal-body">
        <slot />
      </div>
      <footer v-if="$slots.footer" class="pos-modal-foot">
        <slot name="footer" />
      </footer>
    </section>
  </div>
</template>
