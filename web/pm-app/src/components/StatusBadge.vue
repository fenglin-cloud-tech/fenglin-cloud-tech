<script setup>
import { computed } from 'vue'
import {
  BILLING_STATUSES,
  CHANGE_STATUSES,
  COST_STATUSES,
  COST_TYPES,
  HEALTHS,
  ISSUE_LEVELS,
  ISSUE_STATUSES,
  ISSUE_TYPES,
  MILESTONE_STATUSES,
  PRIORITIES,
  PROJECT_STATUSES,
  PROJECT_TYPES,
  REVENUE_METHODS,
  REVENUE_STATUSES,
  TASK_STATUSES,
  TIMESHEET_STATUSES,
  metaOf
} from '../constants'

const props = defineProps({
  kind: { type: String, default: 'project' },
  value: { type: String, default: '' },
  label: { type: String, default: '' },
  tone: { type: String, default: '' }
})

const MAPS = {
  project: PROJECT_STATUSES,
  type: PROJECT_TYPES,
  priority: PRIORITIES,
  health: HEALTHS,
  task: TASK_STATUSES,
  milestone: MILESTONE_STATUSES,
  timesheet: TIMESHEET_STATUSES,
  issue: ISSUE_STATUSES,
  issueType: ISSUE_TYPES,
  level: ISSUE_LEVELS,
  change: CHANGE_STATUSES,
  cost: COST_TYPES,
  costStatus: COST_STATUSES,
  revenue: REVENUE_STATUSES,
  method: REVENUE_METHODS,
  billing: BILLING_STATUSES
}

const meta = computed(() => {
  if (props.label) {
    return { label: props.label, tone: props.tone || 'gray' }
  }
  const map = MAPS[props.kind] || PROJECT_STATUSES
  const found = metaOf(map, props.value)
  return { label: found.label, tone: found.tone || 'gray' }
})
</script>

<template>
  <span class="pm-badge" :class="meta.tone">{{ meta.label }}</span>
</template>
