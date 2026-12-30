<script setup>
import { computed } from 'vue'
import {
  ACCOUNT_LEVELS,
  ACCOUNT_STATUSES,
  ADMISSION_STAGES,
  CAMPAIGN_MEMBER_STATUSES,
  CAMPAIGN_STATUSES,
  CHANNEL_ORDER_STATUSES,
  COMPETITOR_THREATS,
  CONTRACT_STATUSES,
  COUPON_STATUSES,
  DEALER_LEVELS,
  DEALER_STATUSES,
  INVENTORY_REPORT_STATUSES,
  INVOICE_STATUSES,
  LEAD_SOURCES,
  LEAD_STATUSES,
  MAINTENANCE_STATUSES,
  MEMBER_LEVELS,
  MEMBER_STATUSES,
  OPPORTUNITY_STAGES,
  ORDER_PAYMENT_STATUSES,
  ORDER_STATUSES,
  POINT_TYPES,
  QUOTE_STATUSES,
  REBATE_STATUSES,
  RETURN_STATUSES,
  SEGMENT_STATUSES,
  SERVICE_CONTRACT_STATUSES,
  SERVICE_ISSUE_TYPES,
  SERVICE_PRIORITIES,
  SERVICE_REQUEST_STATUSES,
  SHIPMENT_STATUSES,
  SLA_STATUSES,
  TIMELINE_TYPES,
  VISIT_RESULTS,
  metaOf
} from '../constants'

const props = defineProps({
  kind: { type: String, default: 'account' },
  value: { type: String, default: '' },
  label: { type: String, default: '' },
  tone: { type: String, default: '' }
})

const MAPS = {
  account: ACCOUNT_STATUSES,
  level: ACCOUNT_LEVELS,
  lead: LEAD_STATUSES,
  leadSource: LEAD_SOURCES,
  stage: OPPORTUNITY_STAGES,
  quote: QUOTE_STATUSES,
  contract: CONTRACT_STATUSES,
  invoice: INVOICE_STATUSES,
  timeline: TIMELINE_TYPES,
  threat: COMPETITOR_THREATS,
  order: ORDER_STATUSES,
  payment: ORDER_PAYMENT_STATUSES,
  shipment: SHIPMENT_STATUSES,
  return: RETURN_STATUSES,
  member: MEMBER_STATUSES,
  memberLevel: MEMBER_LEVELS,
  points: POINT_TYPES,
  coupon: COUPON_STATUSES,
  campaign: CAMPAIGN_STATUSES,
  campaignMember: CAMPAIGN_MEMBER_STATUSES,
  segment: SEGMENT_STATUSES,
  serviceRequest: SERVICE_REQUEST_STATUSES,
  servicePriority: SERVICE_PRIORITIES,
  serviceIssue: SERVICE_ISSUE_TYPES,
  serviceContract: SERVICE_CONTRACT_STATUSES,
  servicePlan: MAINTENANCE_STATUSES,
  sla: SLA_STATUSES,
  visitResult: VISIT_RESULTS,
  dealer: DEALER_STATUSES,
  dealerLevel: DEALER_LEVELS,
  admission: ADMISSION_STAGES,
  rebate: REBATE_STATUSES,
  channelOrder: CHANNEL_ORDER_STATUSES,
  inventoryReport: INVENTORY_REPORT_STATUSES
}

const meta = computed(() => {
  if (props.label) {
    return { label: props.label, tone: props.tone || 'gray' }
  }
  const map = MAPS[props.kind] || ACCOUNT_STATUSES
  const found = metaOf(map, props.value)
  return { label: found.label, tone: found.tone || 'gray' }
})
</script>

<template>
  <span class="crm-badge" :class="meta.tone">{{ meta.label }}</span>
</template>
