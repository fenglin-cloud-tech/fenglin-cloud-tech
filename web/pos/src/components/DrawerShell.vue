<script setup>
import { onBeforeUnmount, onMounted } from 'vue'

defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  wide: { type: Boolean, default: false }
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
  <div class="pos-drawer-mask" role="presentation" @click.self="emit('close')">
    <aside class="pos-drawer" :style="wide ? 'width: min(900px, 96vw)' : ''" role="dialog" aria-modal="true">
      <header class="pos-drawer-head">
        <div>
          <h2>{{ title }}</h2>
          <p v-if="subtitle" class="pos-drawer-sub">{{ subtitle }}</p>
        </div>
        <button class="pos-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>
      <div class="pos-drawer-body">
        <slot />
      </div>
      <footer v-if="$slots.footer" class="pos-drawer-foot">
        <slot name="footer" />
      </footer>
    </aside>
  </div>
</template>
