<script setup>
import { computed } from 'vue'
import {
  ANDON_LEVELS,
  ANDON_STATUSES,
  ANDON_TYPES,
  BARCODE_STATUSES,
  BOM_STATUSES,
  COST_ELEMENTS,
  COST_RUN_STATUSES,
  COST_STANDARD_STATUSES,
  COST_VARIANCE_TYPES,
  CRITICALITIES,
  DISPATCH_STATUSES,
  DOWNTIME_REASONS,
  ECN_STATUSES,
  EQUIPMENT_STATUSES,
  INSPECTION_STATUSES,
  MAINTENANCE_STATUSES,
  MPS_STATUSES,
  MRP_ORDER_TYPES,
  NCR_SEVERITIES,
  NCR_STATUSES,
  PRIORITIES,
  REPAIR_LEVELS,
  REPAIR_STATUSES,
  ROUTE_STATUSES,
  WIP_STATUSES,
  WORK_ORDER_STATUSES,
  metaOf
} from '../constants'

const props = defineProps({
  kind: { type: String, default: 'bom' },
  value: { type: String, default: '' },
  label: { type: String, default: '' },
  tone: { type: String, default: '' }
})

const MAPS = {
  bom: BOM_STATUSES,
  route: ROUTE_STATUSES,
  ecn: ECN_STATUSES,
  mps: MPS_STATUSES,
  priority: PRIORITIES,
  wo: WORK_ORDER_STATUSES,
  mrpType: MRP_ORDER_TYPES,
  dispatch: DISPATCH_STATUSES,
  barcode: BARCODE_STATUSES,
  andon: ANDON_STATUSES,
  andonType: ANDON_TYPES,
  andonLevel: ANDON_LEVELS,
  inspection: INSPECTION_STATUSES,
  ncr: NCR_STATUSES,
  ncrSeverity: NCR_SEVERITIES,
  equipment: EQUIPMENT_STATUSES,
  criticality: CRITICALITIES,
  maintenance: MAINTENANCE_STATUSES,
  repair: REPAIR_STATUSES,
  repairLevel: REPAIR_LEVELS,
  downtime: DOWNTIME_REASONS,
  costStandard: COST_STANDARD_STATUSES,
  costElement: COST_ELEMENTS,
  costRun: COST_RUN_STATUSES,
  wip: WIP_STATUSES,
  varianceType: COST_VARIANCE_TYPES
}

const meta = computed(() => {
  if (props.label) {
    return { label: props.label, tone: props.tone || 'gray' }
  }
  return metaOf(MAPS[props.kind] || BOM_STATUSES, props.value)
})
</script>

<template>
  <span class="mom-badge" :class="meta.tone">{{ meta.label }}</span>
</template>
