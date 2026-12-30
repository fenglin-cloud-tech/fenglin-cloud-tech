<script setup>
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { FULFILLMENT_STATUSES, FULFILLMENT_TYPES, OMNI_ORDER_STATUSES, PICKUP_STATUSES } from '../../constants'
import { currency, quantity as formatQuantity, timeText } from '../../format'

const props = defineProps({
  order: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'route-auto', 'route-store', 'split', 'ship', 'ready'])

function canShip(fulfillment) {
  return props.actions.ship?.allowed && fulfillment.type !== 'PICKUP' && fulfillment.status === 'RESERVED'
}

function canReady(fulfillment) {
  return props.actions.readyPickup?.allowed && fulfillment.type === 'PICKUP' && fulfillment.status === 'RESERVED'
}
</script>

<template>
  <div>
    <StatusState v-if="loading" state="loading" title="正在加载全渠道订单…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <div v-else-if="order" class="pos-stack">
      <div class="pos-order-facts">
        <div class="pos-fact">
          <span>订单状态</span>
          <StatusBadge :status="order.status" :label="order.statusLabel" :dictionary="OMNI_ORDER_STATUSES" />
        </div>
        <div class="pos-fact"><span>渠道</span><b>{{ order.channelCode }} · {{ order.channelTypeLabel }}</b></div>
        <div class="pos-fact"><span>外部订单号</span><b>{{ order.externalOrderNo }}</b></div>
        <div class="pos-fact"><span>履约门店</span><b>{{ order.splits?.[0]?.storeName || (order.storeId ? '已指定门店' : '待路由') }}</b></div>
        <div class="pos-fact"><span>收货人</span><b>{{ order.receiverName || '—' }} {{ order.receiverPhone || '' }}</b></div>
        <div class="pos-fact"><span>地址</span><b>{{ order.receiverAddress || (order.pickupRequired ? '到店自提' : '—') }}</b></div>
        <div class="pos-fact"><span>金额</span><b>{{ currency(order.totalAmount) }}</b></div>
        <div class="pos-fact"><span>创建时间</span><b>{{ timeText(order.createdAt) }}</b></div>
      </div>

      <div v-if="order.pickup" class="pos-pickup-card">
        <div>
          <span class="pos-field-label">自提码</span>
          <strong class="pos-pickup-code">{{ order.pickup.pickupCode }}</strong>
          <span class="pos-cell-sub">{{ order.pickup.verifiedAt ? `核销于 ${timeText(order.pickup.verifiedAt)}` : '待顾客到店核销' }}</span>
        </div>
        <StatusBadge :status="order.pickup.status" :label="order.pickup.statusLabel" :dictionary="PICKUP_STATUSES" />
      </div>

      <div class="pos-card">
        <div class="pos-card-head">
          <div class="pos-card-title">订单商品 <em>{{ order.lines.length }} 行</em></div>
          <div class="pos-actions">
            <button
              v-if="actions.route?.visible"
              class="pos-btn small"
              type="button"
              :disabled="!actions.route.allowed"
              :title="actions.route.reason"
              @click="emit('route-auto')"
            >自动路由</button>
            <button
              v-if="actions.route?.visible"
              class="pos-btn small"
              type="button"
              :disabled="!actions.route.allowed"
              :title="actions.route.reason"
              @click="emit('route-store')"
            >路由到当前门店</button>
            <button
              v-if="actions.split?.visible"
              class="pos-btn small"
              type="button"
              :disabled="!actions.split.allowed"
              :title="actions.split.reason"
              @click="emit('split')"
            >多门店拆单</button>
          </div>
        </div>
        <div class="pos-card-body">
          <table class="pos-table">
            <thead>
              <tr>
                <th>商品</th>
                <th class="is-right">数量</th>
                <th class="is-right">已履约</th>
                <th class="is-right">单价</th>
                <th class="is-right">金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in order.lines" :key="line.id">
                <td>
                  <span class="pos-cell-main">{{ line.skuName }}</span>
                  <span class="pos-cell-sub">{{ line.skuCode }}</span>
                </td>
                <td class="is-right pos-num">{{ formatQuantity(line.quantity) }}</td>
                <td class="is-right pos-num">{{ formatQuantity(line.fulfilledQuantity) }}</td>
                <td class="is-right pos-num">{{ currency(line.unitPrice) }}</td>
                <td class="is-right pos-num">{{ currency(line.amount) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="pos-card">
        <div class="pos-card-head">
          <div class="pos-card-title">履约单 <em>{{ order.splits?.length || 0 }} 个拆单组</em></div>
        </div>
        <div class="pos-card-body">
          <StatusState
            v-if="!order.splits?.length"
            state="empty"
            title="尚未路由锁库"
            description="已接单订单可通过「自动路由」或「路由到当前门店」生成履约单。"
          />
          <div v-for="split in order.splits" :key="split.id" class="pos-split-block">
            <div class="pos-refund-head">
              <div>
                <strong>{{ split.splitNo }} · {{ split.storeName }}</strong>
                <span class="pos-cell-sub">{{ split.fulfillments.length }} 个履约单 · {{ currency(split.totalAmount) }}</span>
              </div>
              <span class="pos-badge info">{{ split.statusLabel || split.status }}</span>
            </div>
            <table class="pos-table">
              <thead>
                <tr>
                  <th>履约单</th>
                  <th>类型</th>
                  <th>状态</th>
                  <th>物流</th>
                  <th class="is-right">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="fulfillment in split.fulfillments" :key="fulfillment.id">
                  <td>
                    <span class="pos-cell-main">{{ fulfillment.fulfillmentNo }}</span>
                    <span class="pos-cell-sub">{{ fulfillment.lines.length }} 行 · {{ fulfillment.storeName }}</span>
                  </td>
                  <td>
                    <StatusBadge :status="fulfillment.type" :label="fulfillment.typeLabel" :dictionary="FULFILLMENT_TYPES" />
                  </td>
                  <td>
                    <StatusBadge
                      :status="fulfillment.status"
                      :label="fulfillment.statusLabel"
                      :dictionary="FULFILLMENT_STATUSES"
                    />
                  </td>
                  <td>
                    <span v-if="fulfillment.carrier" class="pos-cell-sub">{{ fulfillment.carrier }} · {{ fulfillment.trackingNo }}</span>
                    <span v-else class="pos-muted">—</span>
                  </td>
                  <td class="is-right">
                    <button
                      v-if="canShip(fulfillment)"
                      class="pos-link-btn"
                      type="button"
                      @click="emit('ship', fulfillment)"
                    >发货</button>
                    <button
                      v-else-if="canReady(fulfillment)"
                      class="pos-link-btn"
                      type="button"
                      @click="emit('ready', fulfillment)"
                    >备货完成</button>
                    <span v-else class="pos-muted" style="font-size: 11px;">—</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
