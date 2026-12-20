<script setup>
import { computed } from 'vue'
import {
  CLAUSE_RISK_MAP,
  CONTRACT_STATUS_MAP,
  CONTRACT_TYPE_MAP,
  MILESTONE_STATUS_MAP
} from '../constants'

const APPROVAL_STATUS = {
  APPROVED: { label: '已通过', tone: 'ok' },
  PENDING: { label: '待处理', tone: 'warn' },
  REJECTED: { label: '已驳回', tone: 'danger' }
}

const PARTY_STATUS = {
  ACTIVE: { label: '合作中', tone: 'ok' },
  WATCH: { label: '重点关注', tone: 'warn' },
  BLACKLIST: { label: '黑名单', tone: 'danger' }
}

const props = defineProps({
  value: { type: String, default: '' },
  kind: { type: String, default: 'status' },
  label: { type: String, default: '' },
  tone: { type: String, default: '' }
})

const meta = computed(() => {
  if (props.label) {
    return { label: props.label, tone: props.tone || 'gray' }
  }
  if (props.kind === 'type') {
    return CONTRACT_TYPE_MAP[props.value] || { label: props.value || '—', tone: 'gray' }
  }
  if (props.kind === 'risk') {
    return CLAUSE_RISK_MAP[props.value] || { label: props.value || '—', tone: 'gray' }
  }
  if (props.kind === 'milestone') {
    return MILESTONE_STATUS_MAP[props.value] || { label: props.value || '—', tone: 'gray' }
  }
  if (props.kind === 'approval') {
    return APPROVAL_STATUS[props.value] || { label: props.value || '—', tone: 'gray' }
  }
  if (props.kind === 'party') {
    return PARTY_STATUS[props.value] || { label: props.value || '—', tone: 'gray' }
  }
  return CONTRACT_STATUS_MAP[props.value] || { label: props.value || '—', tone: 'gray' }
})
</script>

<template>
  <span class="grc-badge" :class="meta.tone">{{ meta.label }}</span>
</template>
