<script setup>
import { computed } from 'vue'
import { ASSET_STATUS_MAP, INVENTORY_RESULT_MAP } from '../constants'

const PLAN_STATUS = {
  DRAFT: { label: '待开始', tone: 'gray' },
  IN_PROGRESS: { label: '盘点中', tone: 'warn' },
  COMPLETED: { label: '已完成', tone: 'ok' }
}

const props = defineProps({
  value: { type: String, default: '' },
  kind: { type: String, default: 'asset' },
  label: { type: String, default: '' },
  tone: { type: String, default: '' }
})

const meta = computed(() => {
  if (props.label) {
    return { label: props.label, tone: props.tone || 'gray' }
  }
  if (props.kind === 'task') {
    return INVENTORY_RESULT_MAP[props.value] || { label: props.value || '—', tone: 'gray' }
  }
  if (props.kind === 'plan') {
    return PLAN_STATUS[props.value] || { label: props.value || '—', tone: 'gray' }
  }
  return ASSET_STATUS_MAP[props.value] || { label: props.value || '—', tone: 'gray' }
})
</script>

<template>
  <span class="eam-badge" :class="meta.tone">{{ meta.label }}</span>
</template>
