<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { currency, dateText, percent, quantity, timeText } from '../../format'
import { purchaseActionStates } from '../../permissions'

const props = defineProps({
  order: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  permissionSet: { type: Object, default: null }
})

const emit = defineEmits(['back', 'retry', 'submit', 'approve', 'receive', 'return'])

const states = computed(() => purchaseActionStates(props.order || {}, {
  permissionSet: props.permissionSet,
  kind: 'order'
}))

const blockedReasons = computed(() => Object.values(states.value)
  .filter(item => item.visible && !item.allowed && item.reason)
  .map(item => item.reason))

const APPROVAL_STATUS = {
  APPROVED: { label: '已通过', tone: 'ok' },
  PENDING: { label: '待审批', tone: 'warn' },
  REJECTED: { label: '已驳回', tone: 'danger' },
  WAITING: { label: '未开始', tone: 'gray' }
}

function approvalMeta(status) {
  return APPROVAL_STATUS[status] || { label: status || '—', tone: 'gray' }
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载采购订单…" />
  <StatusState v-else-if="error" state="error" title="采购订单加载失败" :description="error" @retry="emit('retry')" />
  <div v-else-if="order" class="scm-detail">
    <div class="scm-back-line">
      <button class="scm-btn small ghost" type="button" @click="emit('back')">← 返回采购订单列表</button>
      <span>采购订单 / {{ order.no }}</span>
      <span class="scm-muted">创建于 {{ timeText(order.createdAt) }}</span>
    </div>

    <div class="scm-detail-hero">
      <div>
        <div class="scm-detail-title">
          <h2>{{ order.supplierName }}</h2>
          <StatusBadge kind="order" :value="order.status" />
        </div>
        <div class="scm-hero-meta">
          <span class="scm-cell-no">{{ order.no }}</span>
          <span>{{ order.department }}</span>
          <span>采购员 {{ order.buyer }}</span>
          <span>收货仓 {{ order.warehouseName }}</span>
          <span v-if="order.sourceRequisitionNo">来源请购 {{ order.sourceRequisitionNo }}</span>
        </div>
      </div>
      <div class="scm-hero-amount">
        <span>含税金额</span>
        <strong>{{ currency(order.amountWithTax) }}</strong>
        <em>未税 {{ currency(order.totalAmount) }} · 税额 {{ currency(order.taxAmount) }}</em>
      </div>
    </div>

    <div class="scm-detail-toolbar">
      <button
        v-if="states.submit.visible"
        class="scm-btn"
        type="button"
        :disabled="!states.submit.allowed"
        :title="states.submit.reason"
        @click="emit('submit')"
      >
        提交审批
      </button>
      <button
        v-if="states.approve.visible"
        class="scm-btn primary"
        type="button"
        :disabled="!states.approve.allowed"
        :title="states.approve.reason"
        @click="emit('approve')"
      >
        采购审批
      </button>
      <button
        v-if="states.receive.visible"
        class="scm-btn primary"
        type="button"
        :disabled="!states.receive.allowed"
        :title="states.receive.reason"
        @click="emit('receive')"
      >
        办理收货
      </button>
      <button
        v-if="states.returnGoods.visible"
        class="scm-btn danger"
        type="button"
        :disabled="!states.returnGoods.allowed"
        :title="states.returnGoods.reason"
        @click="emit('return')"
      >
        采购退货
      </button>
      <span class="scm-toolbar-note">收货进度 {{ percent(order.receivedRate) }} · 交期 {{ dateText(order.expectedDate) }}</span>
    </div>

    <p v-if="blockedReasons.length" class="scm-action-hint">
      部分操作暂不可用：{{ blockedReasons.join('；') }}
    </p>

    <div class="scm-detail-grid">
      <section class="scm-card">
        <div class="scm-card-head"><h3>订单信息</h3><span class="scm-head-note">{{ order.paymentTerm }}</span></div>
        <div class="scm-card-body">
          <dl class="scm-kv">
            <div class="scm-kv-item"><dt class="scm-kv-label">订单号</dt><dd class="scm-kv-value scm-num">{{ order.no }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">下单日期</dt><dd class="scm-kv-value">{{ dateText(order.orderDate) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">预计交期</dt><dd class="scm-kv-value">{{ dateText(order.expectedDate) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">税率</dt><dd class="scm-kv-value">{{ percent(order.taxRate, 0) }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">收货仓库</dt><dd class="scm-kv-value">{{ order.warehouseName }}</dd></div>
            <div class="scm-kv-item"><dt class="scm-kv-label">来源请购</dt><dd class="scm-kv-value">{{ order.sourceRequisitionNo || '—' }}</dd></div>
            <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">备注</dt><dd class="scm-kv-value">{{ order.remark || '—' }}</dd></div>
          </dl>
        </div>
      </section>

      <section class="scm-card">
        <div class="scm-card-head"><h3>审批链路</h3><span class="scm-head-note">共 {{ (order.approvals || []).length }} 个节点</span></div>
        <div class="scm-card-body">
          <div v-if="!(order.approvals || []).length" class="scm-empty-inline">尚未提交审批，提交后生成审批节点。</div>
          <div v-else class="scm-timeline">
            <article v-for="(node, index) in order.approvals" :key="index" class="scm-timeline-item">
              <div class="scm-timeline-head">
                <strong>{{ node.node }}</strong>
                <span class="scm-badge" :class="approvalMeta(node.status).tone">{{ approvalMeta(node.status).label }}</span>
                <time>{{ node.at ? timeText(node.at) : '—' }}</time>
              </div>
              <p class="scm-timeline-detail">{{ node.approver || '待指派' }} · {{ node.comment || '—' }}</p>
            </article>
          </div>
        </div>
      </section>
    </div>

    <section class="scm-card">
      <div class="scm-card-head">
        <h3>采购明细与收货进度</h3>
        <span class="scm-head-note">移动加权平均成本在收货入库时更新</span>
      </div>
      <div class="scm-card-body" style="padding: 0;">
        <table class="scm-mini-table">
          <thead>
            <tr>
              <th>物料</th>
              <th>规格</th>
              <th class="scm-cell-amount">数量</th>
              <th class="scm-cell-amount">已收 / 已退</th>
              <th class="scm-cell-amount">单价</th>
              <th class="scm-cell-amount">金额</th>
              <th>价格来源</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="line in order.lines" :key="line.id">
              <td>
                <div class="scm-cell-main">
                  <strong>{{ line.materialName }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ line.materialCode }}</span>
                </div>
              </td>
              <td class="scm-muted">{{ line.spec }}</td>
              <td class="scm-cell-amount scm-num">{{ quantity(line.quantity) }} {{ line.unit }}</td>
              <td class="scm-cell-amount scm-num">
                {{ quantity(line.receivedQty) }} / <span class="scm-muted">{{ quantity(line.returnedQty) }}</span>
              </td>
              <td class="scm-cell-amount scm-num">{{ currency(line.unitPrice) }}</td>
              <td class="scm-cell-amount scm-num">{{ currency(line.amount) }}</td>
              <td class="scm-muted">{{ line.priceSource || '—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <section class="scm-card">
      <div class="scm-card-head">
        <h3>收货与退货记录</h3>
        <span class="scm-head-note">{{ (order.receipts || []).length }} 条</span>
      </div>
      <div class="scm-card-body">
        <div v-if="!(order.receipts || []).length" class="scm-empty-inline">暂无收货记录，批准后可办理收货。</div>
        <div v-else class="scm-timeline">
          <article v-for="receipt in order.receipts" :key="receipt.id" class="scm-timeline-item">
            <div class="scm-timeline-head">
              <strong class="scm-cell-no">{{ receipt.no }}</strong>
              <StatusBadge kind="receipt" :value="receipt.type" />
              <time>{{ dateText(receipt.date) }}</time>
            </div>
            <p class="scm-timeline-detail">
              {{ receipt.warehouseName }} · {{ receipt.operator }} · {{ receipt.remark }}
            </p>
            <p class="scm-timeline-detail">
              <span v-for="line in receipt.lines" :key="line.materialCode" class="scm-receipt-line">
                {{ line.materialName }} {{ quantity(line.quantity) }} {{ line.unit }}
              </span>
            </p>
          </article>
        </div>
      </div>
    </section>
  </div>
</template>
