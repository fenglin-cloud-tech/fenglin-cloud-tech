<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import DrawerShell from '../DrawerShell.vue'
import OmniOrderDetail from './OmniOrderDetail.vue'
import OmniAcceptDialog from './OmniAcceptDialog.vue'
import OmniSplitDialog from './OmniSplitDialog.vue'
import ShipDialog from './ShipDialog.vue'
import { OMNI_ORDER_STATUSES } from '../../constants'
import { omniActionStates } from '../../permissions'
import { currency, timeText } from '../../format'

const props = defineProps({
  client: { type: Object, required: true },
  permissionSet: { type: Object, required: true },
  channels: { type: Array, default: () => [] },
  stores: { type: Array, default: () => [] },
  storeId: { type: String, default: '' }
})

const emit = defineEmits(['toast'])

const orders = reactive({ items: [], loading: false, error: '' })
const filters = reactive({ keyword: '', status: 'ALL' })
const page = ref(1)
const size = ref(10)
const pickupCode = ref('')
const detail = reactive({ open: false, loading: false, error: '', order: null })
const dialogs = reactive({ accept: false, split: false, ship: false })
const acceptState = reactive({ submitting: false, error: '' })
const splitState = reactive({ submitting: false, error: '', order: null })
const shipState = reactive({ submitting: false, error: '', fulfillment: null })

const filteredOrders = computed(() => orders.items.filter(item => {
  const keyword = filters.keyword.trim().toLowerCase()
  const matched = !keyword
    || `${item.omniNo}${item.externalOrderNo}${item.receiverName || ''}${item.memberName || ''}${item.pickupCode || ''}`
      .toLowerCase().includes(keyword)
  return matched && (filters.status === 'ALL' || item.status === filters.status)
}))

const pagedOrders = computed(() => {
  const start = (page.value - 1) * size.value
  return filteredOrders.value.slice(start, start + size.value)
})

const detailActions = computed(() => omniActionStates(detail.order || {}, { permissionSet: props.permissionSet }))

const statusCounts = computed(() => {
  const counts = {}
  orders.items.forEach(item => {
    counts[item.status] = (counts[item.status] || 0) + 1
  })
  return counts
})

async function loadOrders() {
  orders.loading = true
  orders.error = ''
  try {
    orders.items = await props.client.omniOrders({}) || []
  } catch (error) {
    orders.items = []
    orders.error = error.message
  } finally {
    orders.loading = false
  }
}

async function openDetail(item) {
  detail.open = true
  detail.loading = true
  detail.error = ''
  detail.order = item
  try {
    detail.order = await props.client.omniOrder(item.id)
  } catch (error) {
    detail.error = error.message
  } finally {
    detail.loading = false
  }
}

async function refreshDetail(id) {
  if (!id) {
    return
  }
  try {
    detail.order = await props.client.omniOrder(id)
    detail.open = true
  } catch (error) {
    detail.error = error.message
  }
}

async function routeAuto() {
  try {
    const updated = await props.client.routeOmniOrder(detail.order.id, { strategy: 'AUTO' })
    detail.order = updated
    await loadOrders()
    emit('toast', `已自动路由到 ${updated.splits?.[0]?.storeName || updated.storeId} 并锁定库存`)
  } catch (error) {
    emit('toast', `路由失败：${error.message}`)
  }
}

async function routeCurrentStore() {
  if (!props.storeId) {
    emit('toast', '请先在顶部选择履约门店')
    return
  }
  try {
    const updated = await props.client.routeOmniOrder(detail.order.id, {
      storeId: props.storeId,
      strategy: 'STORE'
    })
    detail.order = updated
    await loadOrders()
    emit('toast', `已路由到当前门店 ${updated.splits?.[0]?.storeName || ''} 并锁定库存`)
  } catch (error) {
    emit('toast', `路由失败：${error.message}`)
  }
}

function openSplit() {
  splitState.order = detail.order
  splitState.error = ''
  dialogs.split = true
}

async function submitSplit(body) {
  splitState.submitting = true
  splitState.error = ''
  try {
    const updated = await props.client.splitOmniOrder(splitState.order.id, body)
    dialogs.split = false
    detail.order = updated
    await loadOrders()
    emit('toast', `拆单完成，共 ${updated.splits.length} 个门店履约单`)
  } catch (error) {
    splitState.error = error.message
  } finally {
    splitState.submitting = false
  }
}

function openShip(fulfillment) {
  shipState.fulfillment = fulfillment
  shipState.error = ''
  dialogs.ship = true
}

async function submitShip(body) {
  shipState.submitting = true
  shipState.error = ''
  try {
    const updated = await props.client.shipFulfillment(shipState.fulfillment.id, body)
    dialogs.ship = false
    detail.order = updated
    await loadOrders()
    emit('toast', `履约单 ${shipState.fulfillment.fulfillmentNo} 已发货`)
  } catch (error) {
    shipState.error = error.message
  } finally {
    shipState.submitting = false
  }
}

async function readyPickup(fulfillment) {
  try {
    const updated = await props.client.readyPickup(fulfillment.id)
    detail.order = updated
    await loadOrders()
    emit('toast', `自提履约单 ${fulfillment.fulfillmentNo} 已备货完成，等待顾客核销`)
  } catch (error) {
    emit('toast', `备货失败：${error.message}`)
  }
}

async function verifyPickup() {
  const code = pickupCode.value.trim()
  if (!code) {
    emit('toast', '请输入自提码')
    return
  }
  try {
    const updated = await props.client.verifyPickup(code)
    pickupCode.value = ''
    detail.order = updated
    detail.open = true
    await loadOrders()
    emit('toast', `自提码 ${code} 核销成功，订单 ${updated.omniNo} 状态 ${updated.statusLabel}`)
  } catch (error) {
    emit('toast', `核销失败：${error.message}`)
  }
}

function openAccept() {
  acceptState.error = ''
  dialogs.accept = true
}

async function submitAccept(body) {
  acceptState.submitting = true
  acceptState.error = ''
  try {
    const order = await props.client.acceptOmniOrder(body)
    dialogs.accept = false
    await loadOrders()
    await openDetail(order)
    emit('toast', `外部订单 ${order.externalOrderNo} 已接入（${order.omniNo}）`)
  } catch (error) {
    acceptState.error = error.message
  } finally {
    acceptState.submitting = false
  }
}

onMounted(loadOrders)
watch(() => props.storeId, () => {
  if (detail.order && detail.open) {
    detail.order = orders.items.find(item => item.id === detail.order.id) || detail.order
  }
})
</script>

<template>
  <section>
    <div class="pos-toolbar">
      <div class="pos-filter-row">
        <label class="pos-field is-wide">
          <span class="pos-field-label">关键词</span>
          <input v-model="filters.keyword" class="pos-input" type="search" placeholder="全渠道单号 / 外部单号 / 收货人 / 自提码" />
        </label>
        <label class="pos-field">
          <span class="pos-field-label">订单状态</span>
          <select v-model="filters.status" class="pos-select">
            <option value="ALL">全部状态</option>
            <option v-for="item in OMNI_ORDER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="pos-field">
          <span class="pos-field-label">自提核销</span>
          <div class="pos-inline">
            <input v-model="pickupCode" class="pos-input" type="text" placeholder="输入自提码" @keyup.enter="verifyPickup" />
            <button
              class="pos-btn small"
              type="button"
              :disabled="!detailActions.verify.visible"
              @click="verifyPickup"
            >核销</button>
          </div>
        </label>
      </div>
      <div class="pos-actions">
        <button class="pos-btn small" type="button" @click="loadOrders">刷新</button>
        <button
          v-if="detailActions.accept.visible"
          class="pos-btn primary"
          type="button"
          @click="openAccept"
        >接入外部订单</button>
      </div>
    </div>

    <div class="pos-status-tabs">
      <button
        class="pos-status-tab"
        :class="{ active: filters.status === 'ALL' }"
        type="button"
        @click="filters.status = 'ALL'; page = 1"
      >全部 <em>{{ orders.items.length }}</em></button>
      <button
        v-for="item in OMNI_ORDER_STATUSES"
        :key="item.value"
        class="pos-status-tab"
        :class="{ active: filters.status === item.value }"
        type="button"
        @click="filters.status = item.value; page = 1"
      >{{ item.label }} <em>{{ statusCounts[item.value] || 0 }}</em></button>
    </div>

    <StatusState v-if="orders.loading" state="loading" title="正在加载全渠道订单…" />
    <StatusState v-else-if="orders.error" state="error" :description="orders.error" @retry="loadOrders" />
    <StatusState
      v-else-if="!pagedOrders.length"
      state="empty"
      title="没有符合条件的全渠道订单"
      description="可接入外部订单或调整关键词与状态筛选。"
    />
    <template v-else>
      <div class="pos-table-wrap">
        <table class="pos-table" style="min-width: 1120px;">
          <thead>
            <tr>
              <th>全渠道单号</th>
              <th>渠道 / 外部单号</th>
              <th>收货人</th>
              <th>履约门店</th>
              <th>自提</th>
              <th class="is-right">金额</th>
              <th>状态</th>
              <th>创建时间</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="order in pagedOrders" :key="order.id">
              <td>
                <button class="pos-link-btn" type="button" @click="openDetail(order)">{{ order.omniNo }}</button>
                <span class="pos-cell-sub">{{ order.lines.length }} 行 · {{ order.channelTypeLabel }}</span>
              </td>
              <td>
                <span class="pos-cell-main">{{ order.channelCode }}</span>
                <span class="pos-cell-sub">{{ order.externalOrderNo }}</span>
              </td>
              <td>
                <span class="pos-cell-main">{{ order.receiverName || order.memberName || '—' }}</span>
                <span class="pos-cell-sub">{{ order.receiverPhone || '—' }}</span>
              </td>
              <td>{{ order.splits?.[0]?.storeName || (order.storeId ? '已指定门店' : '待路由') }}</td>
              <td>
                <span v-if="order.pickupRequired" class="pos-badge copper">{{ order.pickupCode || '自提' }}</span>
                <span v-else class="pos-muted">—</span>
              </td>
              <td class="is-right pos-num">{{ currency(order.totalAmount) }}</td>
              <td>
                <StatusBadge :status="order.status" :label="order.statusLabel" :dictionary="OMNI_ORDER_STATUSES" />
              </td>
              <td>{{ timeText(order.createdAt) }}</td>
              <td class="is-right">
                <div class="pos-actions">
                  <button class="pos-link-btn" type="button" @click="openDetail(order)">详情</button>
                  <button
                    v-if="order.status === 'ACCEPTED' && permissionSet.has('crm:omni:write')"
                    class="pos-link-btn"
                    type="button"
                    @click="openDetail(order)"
                  >路由</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager
        :total="filteredOrders.length"
        :page="page"
        :size="size"
        @change="value => page = value"
        @size-change="value => { size = value; page = 1 }"
      />
    </template>

    <DrawerShell
      v-if="detail.open"
      :title="detail.order?.omniNo || '全渠道订单详情'"
      :subtitle="detail.order ? `${detail.order.channelCode} · ${detail.order.externalOrderNo}` : ''"
      wide
      @close="detail.open = false"
    >
      <OmniOrderDetail
        :order="detail.order"
        :loading="detail.loading"
        :error="detail.error"
        :actions="detailActions"
        @retry="refreshDetail(detail.order?.id)"
        @route-auto="routeAuto"
        @route-store="routeCurrentStore"
        @split="openSplit"
        @ship="openShip"
        @ready="readyPickup"
      />
    </DrawerShell>

    <OmniAcceptDialog
      v-if="dialogs.accept"
      :client="client"
      :channels="channels"
      :stores="stores"
      :default-store-id="storeId"
      :submitting="acceptState.submitting"
      :error="acceptState.error"
      @close="dialogs.accept = false"
      @submit="submitAccept"
    />

    <OmniSplitDialog
      v-if="dialogs.split && splitState.order"
      :order="splitState.order"
      :stores="stores"
      :client="client"
      :submitting="splitState.submitting"
      :error="splitState.error"
      @close="dialogs.split = false"
      @submit="submitSplit"
    />

    <ShipDialog
      v-if="dialogs.ship && shipState.fulfillment"
      :fulfillment="shipState.fulfillment"
      :submitting="shipState.submitting"
      :error="shipState.error"
      @close="dialogs.ship = false"
      @submit="submitShip"
    />
  </section>
</template>
