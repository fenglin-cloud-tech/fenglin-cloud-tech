<script setup>
import { computed, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import {
  WORK_ORDER_PRIORITIES,
  WORK_ORDER_PRIORITY_MAP,
  WORK_ORDER_STATUSES,
  WORK_ORDER_STATUS_MAP,
  WORK_ORDER_TYPES,
  WORK_ORDER_TYPE_MAP
} from '../../constants'

const props = defineProps({
  orders: { type: Array, default: () => [] },
  buildings: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  writeState: { type: Object, default: () => ({ visible: false, allowed: false, reason: '' }) }
})

const emit = defineEmits(['create', 'action', 'retry'])

const typeFilter = ref('ALL')
const statusFilter = ref('ALL')
const keyword = ref('')

const stats = computed(() => {
  const list = props.orders
  return {
    pending: list.filter(item => item.status === 'PENDING').length,
    accepted: list.filter(item => item.status === 'ACCEPTED').length,
    processing: list.filter(item => item.status === 'PROCESSING').length,
    completed: list.filter(item => item.status === 'COMPLETED').length,
    overdue: list.filter(item => item.overdue).length
  }
})

const filtered = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return props.orders.filter(item => {
    if (typeFilter.value !== 'ALL' && item.type !== typeFilter.value) {
      return false
    }
    if (statusFilter.value !== 'ALL' && item.status !== statusFilter.value) {
      return false
    }
    if (!text) {
      return true
    }
    return [item.no, item.title, item.location, item.reporter, item.assignee]
      .join(' ')
      .toLowerCase()
      .includes(text)
  })
})

function typeMeta(order) {
  return WORK_ORDER_TYPE_MAP[order.type] || { label: order.type, tone: 'gray' }
}

function statusMeta(order) {
  return WORK_ORDER_STATUS_MAP[order.status] || { label: order.status, tone: 'gray' }
}

function priorityMeta(order) {
  return WORK_ORDER_PRIORITY_MAP[order.priority] || { label: order.priority, tone: 'gray' }
}

function canAccept(order) {
  return props.writeState?.allowed && order.status === 'PENDING'
}

function canComplete(order) {
  return props.writeState?.allowed && ['ACCEPTED', 'PROCESSING'].includes(order.status)
}
</script>

<template>
  <StatusState v-if="error" state="error" title="物业工单加载失败" :description="error" @retry="emit('retry')" />

  <div v-else class="eam-workorder-layout">
    <section class="eam-workorder-stats">
      <div class="eam-workorder-stat is-warn">
        <span>待接单</span>
        <strong>{{ stats.pending }}</strong>
      </div>
      <div class="eam-workorder-stat is-info">
        <span>已接单</span>
        <strong>{{ stats.accepted }}</strong>
      </div>
      <div class="eam-workorder-stat is-copper">
        <span>处理中</span>
        <strong>{{ stats.processing }}</strong>
      </div>
      <div class="eam-workorder-stat is-ok">
        <span>已完成</span>
        <strong>{{ stats.completed }}</strong>
      </div>
      <div class="eam-workorder-stat is-danger">
        <span>超时未完成</span>
        <strong>{{ stats.overdue }}</strong>
      </div>
    </section>

    <section class="eam-table-wrap">
      <div class="eam-seat-toolbar">
        <div>
          <h2>物业工单</h2>
          <span class="eam-muted">
            报修 / 保洁 / 安保统一受理 · 当前 {{ filtered.length }} 条
            <template v-if="!writeState?.visible"> · {{ writeState?.reason }}</template>
          </span>
        </div>
        <div class="eam-filters">
          <label class="eam-field">
            <span class="eam-field-label">类型</span>
            <select v-model="typeFilter" class="eam-select">
              <option value="ALL">全部类型</option>
              <option v-for="item in WORK_ORDER_TYPES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <label class="eam-field">
            <span class="eam-field-label">状态</span>
            <select v-model="statusFilter" class="eam-select">
              <option value="ALL">全部状态</option>
              <option v-for="item in WORK_ORDER_STATUSES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <div class="eam-search">
            <input v-model="keyword" class="eam-input" type="search" placeholder="工单号 / 标题 / 位置" />
          </div>
          <button
            class="eam-btn small primary"
            type="button"
            :disabled="!writeState?.allowed"
            :title="writeState?.allowed ? '新建物业工单' : writeState?.reason"
            @click="emit('create')"
          >
            新建工单
          </button>
        </div>
      </div>

      <div style="overflow-x: auto;">
        <table class="eam-table" aria-label="物业工单">
          <thead>
            <tr>
              <th style="width: 136px;">工单号</th>
              <th style="width: 74px;">类型</th>
              <th>标题 / 位置</th>
              <th style="width: 84px;">优先级</th>
              <th style="width: 90px;">状态</th>
              <th style="width: 108px;">报修人</th>
              <th style="width: 130px;">处理人</th>
              <th style="width: 144px;">创建时间</th>
              <th style="width: 158px;"></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="order in filtered" :key="order.id">
              <td class="eam-cell-no">{{ order.no }}</td>
              <td>
                <span class="eam-badge" :class="typeMeta(order).tone">{{ typeMeta(order).label }}</span>
              </td>
              <td>
                <div class="eam-cell-main">
                  <strong>{{ order.title }}</strong>
                  <span class="eam-cell-sub">{{ order.buildingName }} · {{ order.location }}</span>
                </div>
              </td>
              <td>
                <StatusBadge :label="priorityMeta(order).label" :tone="priorityMeta(order).tone" />
              </td>
              <td>
                <StatusBadge :label="statusMeta(order).label" :tone="statusMeta(order).tone" />
              </td>
              <td>{{ order.reporter }}</td>
              <td>{{ order.assignee || '—' }}</td>
              <td class="eam-num">
                {{ order.createdAt }}
                <div v-if="order.overdue" class="eam-danger-text" style="font-size: 11px;">
                  已超 {{ order.slaHours }} 小时响应时限
                </div>
              </td>
              <td>
                <div class="eam-task-row-actions">
                  <button
                    v-if="order.status === 'PENDING'"
                    class="eam-btn small primary"
                    type="button"
                    :disabled="!canAccept(order)"
                    :title="writeState?.allowed ? '接单并指派处理人' : writeState?.reason"
                    @click="emit('action', { order, action: 'accept' })"
                  >
                    接单
                  </button>
                  <button
                    v-if="['ACCEPTED', 'PROCESSING'].includes(order.status)"
                    class="eam-btn small"
                    type="button"
                    :disabled="!canComplete(order)"
                    :title="writeState?.allowed ? '标记处理完成' : writeState?.reason"
                    @click="emit('action', { order, action: 'complete' })"
                  >
                    完成
                  </button>
                  <span v-if="order.status === 'COMPLETED'" class="eam-muted" style="font-size: 11.5px;">
                    {{ order.completedAt }}
                  </span>
                </div>
              </td>
            </tr>
            <tr v-if="!filtered.length">
              <td colspan="9" class="eam-muted" style="text-align: center; padding: 26px;">
                当前筛选条件下没有物业工单。
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>
