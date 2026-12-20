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
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <aside class="crm-drawer" :style="wide ? 'width: min(820px, 96vw)' : ''" role="dialog" aria-modal="true">
      <header class="crm-drawer-head">
        <div>
          <h2>{{ title }}</h2>
          <p v-if="subtitle" class="crm-drawer-sub">{{ subtitle }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>
      <div class="crm-drawer-body">
        <slot />
      </div>
      <footer v-if="$slots.footer" class="crm-drawer-foot">
        <slot name="footer" />
      </footer>
    </aside>
  </div>
</template>
