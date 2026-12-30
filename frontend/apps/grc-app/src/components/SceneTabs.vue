<script setup>
defineProps({
  scenes: { type: Array, default: () => [] },
  active: { type: String, default: '' }
})

const emit = defineEmits(['change'])
</script>

<template>
  <nav class="grc-scene-tabs" aria-label="场景导航">
    <button
      v-for="scene in scenes"
      :key="scene.key"
      class="grc-scene-tab"
      :class="{ active: active === scene.key }"
      type="button"
      @click="emit('change', scene.key)"
    >
      {{ scene.label }}
    </button>
  </nav>
</template>
