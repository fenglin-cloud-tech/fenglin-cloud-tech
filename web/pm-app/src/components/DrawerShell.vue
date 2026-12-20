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
  <div class="pm-drawer-mask" role="presentation" @click.self="emit('close')">
    <aside class="pm-drawer" :style="wide ? 'width: min(880px, 96vw)' : ''" role="dialog" aria-modal="true">
      <header class="pm-drawer-head">
        <div>
          <h2>{{ title }}</h2>
          <p v-if="subtitle" class="pm-drawer-sub">{{ subtitle }}</p>
        </div>
        <button class="pm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>
      <div class="pm-drawer-body">
        <slot />
      </div>
      <footer v-if="$slots.footer" class="pm-drawer-foot">
        <slot name="footer" />
      </footer>
    </aside>
  </div>
</template>
