<script setup>
defineProps({
  notes: { type: Array, default: () => [] },
  suffix: { type: String, default: '相关新增与办理入口已隐藏，已有数据仍可查看。' }
})
</script>

<template>
  <div v-if="notes.length" class="grc-permission-note" role="note">
    <span class="grc-permission-icon" aria-hidden="true">!</span>
    <span>
      当前账号缺少
      <code v-for="(item, index) in notes" :key="item.permission">
        {{ item.label }}（{{ item.permission }}）<template v-if="index < notes.length - 1">、</template>
      </code>
      {{ suffix }}
    </span>
  </div>
</template>
