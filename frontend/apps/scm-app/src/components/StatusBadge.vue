<script setup>
import { computed } from 'vue'
import {
  CARRIER_LEVELS,
  CARRIER_STATUSES,
  EVALUATION_LEVELS,
  EXCEPTION_LEVELS,
  EXCEPTION_STATUSES,
  EXCEPTION_TYPES,
  FORECAST_METHODS,
  FREIGHT_STATUSES,
  KITTING_STATUSES,
  MOVEMENT_TYPES,
  ORDER_STATUSES,
  PLAN_STATUSES,
  POLICY_TYPES,
  RECEIPT_TYPES,
  REQUISITION_STATUSES,
  RESERVATION_STATUSES,
  RFQ_STATUSES,
  SHORTAGE_LEVELS,
  STOCKTAKE_STATUSES,
  SUGGESTION_STATUSES,
  SUGGESTION_TYPES,
  SUPPLIER_CATEGORIES,
  SUPPLIER_GRADES,
  SUPPLIER_STATUSES,
  TRANSPORT_MODES,
  URGENCY_LEVELS,
  WAYBILL_STATUSES,
  metaOf
} from '../constants'

const props = defineProps({
  kind: { type: String, default: 'supplier' },
  value: { type: String, default: '' },
  label: { type: String, default: '' },
  tone: { type: String, default: '' }
})

const MAPS = {
  supplier: SUPPLIER_STATUSES,
  category: SUPPLIER_CATEGORIES,
  grade: SUPPLIER_GRADES,
  level: EVALUATION_LEVELS,
  requisition: REQUISITION_STATUSES,
  rfq: RFQ_STATUSES,
  order: ORDER_STATUSES,
  receipt: RECEIPT_TYPES,
  movement: MOVEMENT_TYPES,
  stocktake: STOCKTAKE_STATUSES,
  reservation: RESERVATION_STATUSES,
  carrier: CARRIER_STATUSES,
  carrierLevel: CARRIER_LEVELS,
  mode: TRANSPORT_MODES,
  plan: PLAN_STATUSES,
  waybill: WAYBILL_STATUSES,
  freight: FREIGHT_STATUSES,
  exceptionType: EXCEPTION_TYPES,
  exception: EXCEPTION_STATUSES,
  exceptionLevel: EXCEPTION_LEVELS,
  policy: POLICY_TYPES,
  forecastMethod: FORECAST_METHODS,
  suggestionType: SUGGESTION_TYPES,
  suggestion: SUGGESTION_STATUSES,
  urgency: URGENCY_LEVELS,
  kitting: KITTING_STATUSES,
  shortageLevel: SHORTAGE_LEVELS
}

const STOCK_STATUS = [
  { value: 'NORMAL', label: '正常', tone: 'ok' },
  { value: 'BELOW_SAFETY', label: '低于安全库存', tone: 'warn' },
  { value: 'OUT_OF_STOCK', label: '无可用库存', tone: 'danger' }
]

const meta = computed(() => {
  if (props.label) {
    return { label: props.label, tone: props.tone || 'gray' }
  }
  if (props.kind === 'stock') {
    return metaOf(STOCK_STATUS, props.value)
  }
  return metaOf(MAPS[props.kind] || SUPPLIER_STATUSES, props.value)
})
</script>

<template>
  <span class="scm-badge" :class="meta.tone">{{ meta.label }}</span>
</template>
