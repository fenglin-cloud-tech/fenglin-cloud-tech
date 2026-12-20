<script setup>
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { OMNI_CHANNEL_TYPES } from '../../constants'
import { dateText } from '../../format'

defineProps({
  items: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['create', 'retry'])
</script>

<template>
  <section>
    <div class="pos-toolbar">
      <div class="pos-filter-row">
        <span class="pos-muted" style="font-size: 12px;">
          全渠道接入：天猫、小程序、抖音、美团等外部订单统一进入门店履约池，按 channelCode + externalOrderNo 幂等。
        </span>
      </div>
      <div class="pos-actions">
        <button class="pos-btn small" type="button" @click="emit('retry')">刷新</button>
        <button
          v-if="actions.accept?.visible"
          class="pos-btn primary"
          type="button"
          @click="emit('create')"
        >新增渠道</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载全渠道…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!items.length" state="empty" title="暂无全渠道" description="点击「新增渠道」接入第一个外部渠道。" />
    <div v-else class="pos-channel-grid">
      <div v-for="item in items" :key="item.id" class="pos-channel-card">
        <div class="pos-channel-head">
          <strong>{{ item.channelName }}</strong>
          <StatusBadge :status="item.channelType" :label="item.channelTypeLabel" :dictionary="OMNI_CHANNEL_TYPES" />
        </div>
        <span class="pos-channel-code">{{ item.channelCode }}</span>
        <span class="pos-cell-sub">{{ item.remark || '未填写说明' }}</span>
        <div class="pos-channel-foot">
          <span class="pos-badge" :class="item.status === 'ACTIVE' ? 'ok' : 'gray'">{{ item.statusLabel }}</span>
          <span class="pos-muted">接入 {{ dateText(item.createdAt) }}</span>
        </div>
      </div>
    </div>
  </section>
</template>
