<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { currency, dateText, percent, timeText } from '../../format'

const props = defineProps({
  order: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'confirm', 'allocate', 'ship', 'receive', 'return', 'payment', 'invoice'])

const totals = computed(() => {
  const lines = props.order?.lines || []
  const gross = lines.reduce((total, line) => total + Number(line.quantity || 0) * Number(line.unitPrice || 0), 0)
  const net = lines.reduce((total, line) => total + Number(line.quantity || 0) * Number(line.unitPrice || 0) * (1 - Number(line.discountRate || 0)), 0)
  const amount = Number(props.order?.amount || 0)
  return {
    gross,
    net,
    tax: Math.max(0, amount - net),
    amount
  }
})

const sourceLabel = computed(() => {
  const source = props.order?.source
  if (source === 'QUOTE') {
    return '报价转入'
  }
  if (source === 'CONTRACT') {
    return '合同转入'
  }
  return '手工创建'
})
</script>

<template>
  <div class="crm-page-stack">
    <StatusState v-if="loading" state="loading" title="正在加载订单与履约详情…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else-if="order">
      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">
            {{ order.no }}
            <StatusBadge kind="order" :value="order.status" />
            <StatusBadge kind="payment" :value="order.paymentStatus" />
          </div>
          <span class="crm-cell-no">{{ order.accountName }}</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-stat-grid" style="margin-bottom: 14px;">
            <div class="crm-stat is-accent">
              <span class="crm-stat-label">订单含税金额</span>
              <strong class="crm-stat-value is-currency">{{ currency(order.amount) }}</strong>
              <div class="crm-stat-foot"><span>{{ sourceLabel }}</span><span class="crm-muted">CNY</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">已回款</span>
              <strong class="crm-stat-value is-currency">{{ currency(order.paidAmount) }}</strong>
              <div class="crm-stat-foot"><span>回款比例</span><span class="crm-ok-text">{{ percent(order.amount ? order.paidAmount / order.amount : 0, 1) }}</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">待回款</span>
              <strong class="crm-stat-value is-currency">{{ currency(order.outstandingAmount) }}</strong>
              <div class="crm-stat-foot"><span>关联发票</span><span class="crm-muted">{{ order.invoiceCount }} 张</span></div>
            </div>
            <div class="crm-stat">
              <span class="crm-stat-label">履约进度</span>
              <strong class="crm-stat-value">{{ order.shipmentCount }} / {{ order.returnCount }}</strong>
              <div class="crm-stat-foot"><span>发货 / 退货</span><span class="crm-muted">次</span></div>
            </div>
          </div>

          <dl class="crm-facts">
            <div class="crm-fact"><dt>订单名称</dt><dd>{{ order.name || '—' }}</dd></div>
            <div class="crm-fact"><dt>客户</dt><dd>{{ order.accountName || '—' }}</dd></div>
            <div class="crm-fact"><dt>来源单据</dt><dd>{{ order.quote?.no || order.contract?.no || '—' }}</dd></div>
            <div class="crm-fact"><dt>负责人</dt><dd>{{ order.owner || '—' }}</dd></div>
            <div class="crm-fact"><dt>下单日期</dt><dd>{{ dateText(order.orderDate) }}</dd></div>
            <div class="crm-fact"><dt>预计交付</dt><dd>{{ dateText(order.expectedDeliveryDate) }}</dd></div>
            <div class="crm-fact"><dt>联系人</dt><dd>{{ order.contactName || '—' }} {{ order.contactPhone || '' }}</dd></div>
            <div class="crm-fact"><dt>收货地址</dt><dd>{{ order.shippingAddress || '—' }}</dd></div>
            <div v-if="order.remark" class="crm-fact span-2"><dt>备注</dt><dd>{{ order.remark }}</dd></div>
          </dl>

          <div class="crm-actions" style="justify-content: flex-start; margin-top: 16px;">
            <button
              v-if="actions.confirm?.visible"
              class="crm-btn primary small"
              type="button"
              :disabled="!actions.confirm.allowed"
              :title="actions.confirm.reason"
              @click="emit('confirm')"
            >
              确认订单
            </button>
            <button
              v-if="actions.allocate?.visible"
              class="crm-btn copper small"
              type="button"
              :disabled="!actions.allocate.allowed"
              :title="actions.allocate.reason"
              @click="emit('allocate')"
            >
              分配库存
            </button>
            <button
              v-if="actions.ship?.visible"
              class="crm-btn copper small"
              type="button"
              :disabled="!actions.ship.allowed"
              :title="actions.ship.reason"
              @click="emit('ship')"
            >
              登记发货
            </button>
            <button
              v-if="actions.receive?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.receive.allowed"
              :title="actions.receive.reason"
              @click="emit('receive')"
            >
              确认签收
            </button>
            <button
              v-if="actions.return?.visible"
              class="crm-btn danger small"
              type="button"
              :disabled="!actions.return.allowed"
              :title="actions.return.reason"
              @click="emit('return')"
            >
              发起退货
            </button>
            <button
              v-if="actions.payment?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.payment.allowed"
              :title="actions.payment.reason"
              @click="emit('payment')"
            >
              登记回款
            </button>
            <button
              v-if="actions.invoice?.visible"
              class="crm-btn small"
              type="button"
              :disabled="!actions.invoice.allowed"
              :title="actions.invoice.reason"
              @click="emit('invoice')"
            >
              关联发票
            </button>
            <span v-if="!actions.confirm?.visible" class="crm-muted" style="font-size: 11.5px;">
              {{ actions.confirm?.reason }}，仅可查看订单与履约记录。
            </span>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">订单行项目 <em>{{ order.lineCount }} 行</em></div>
          <span class="crm-muted" style="font-size: 11px;">税率 {{ percent(order.taxRate, 0) }}</span>
        </div>
        <div class="crm-card-body">
          <table class="crm-lines">
            <thead>
              <tr>
                <th>项目名称</th>
                <th>规格</th>
                <th style="width: 50px;">单位</th>
                <th class="is-right" style="width: 64px;">数量</th>
                <th class="is-right" style="width: 110px;">单价</th>
                <th class="is-right" style="width: 70px;">折扣</th>
                <th class="is-right" style="width: 110px;">行金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="line in order.lines" :key="line.id">
                <td>{{ line.itemName }}</td>
                <td class="crm-muted">{{ line.spec || '—' }}</td>
                <td>{{ line.unit }}</td>
                <td class="is-right crm-num">{{ line.quantity }}</td>
                <td class="is-right crm-num">{{ currency(line.unitPrice) }}</td>
                <td class="is-right crm-num">{{ percent(line.discountRate, 1) }}</td>
                <td class="is-right crm-num">
                  {{ currency(Number(line.quantity) * Number(line.unitPrice) * (1 - Number(line.discountRate || 0))) }}
                </td>
              </tr>
            </tbody>
          </table>
          <div class="crm-totals">
            <div class="crm-totals-row"><span>未折扣合计</span><span class="crm-num">{{ currency(totals.gross) }}</span></div>
            <div class="crm-totals-row"><span>未税金额</span><span class="crm-num">{{ currency(totals.net) }}</span></div>
            <div class="crm-totals-row"><span>税额</span><span class="crm-num">{{ currency(totals.tax) }}</span></div>
            <div class="crm-totals-row is-total"><span>含税总额</span><span class="crm-num">{{ currency(totals.amount) }}</span></div>
          </div>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">发货与签收 <em>{{ order.shipmentCount }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">承运商 / 运单号 / 签收状态</span>
        </div>
        <div class="crm-card-body">
          <div v-if="order.shipments?.length" class="crm-version-list">
            <div v-for="shipment in order.shipments" :key="shipment.id" class="crm-version">
              <div>
                <strong>{{ shipment.no }}</strong>
                <StatusBadge kind="shipment" :value="shipment.status" style="margin-left: 6px;" />
                <div class="crm-version-note">
                  {{ shipment.carrier }} · {{ shipment.trackingNo }} · 收件人 {{ shipment.receiver || '—' }}
                </div>
              </div>
              <div style="text-align: right;">
                <div class="crm-cell-no">发货 {{ timeText(shipment.shippedAt) }}</div>
                <div class="crm-version-note">
                  {{ shipment.signedAt ? `签收 ${timeText(shipment.signedAt)}` : '待到货签收' }}
                </div>
              </div>
            </div>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">尚未发货，确认订单后可登记发货信息。</p>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">退货记录 <em>{{ order.returnCount }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">退款金额与处理状态</span>
        </div>
        <div class="crm-card-body">
          <div v-if="order.returns?.length" class="crm-version-list">
            <div v-for="record in order.returns" :key="record.id" class="crm-version">
              <div>
                <strong>{{ record.no }}</strong>
                <StatusBadge kind="return" :value="record.status" style="margin-left: 6px;" />
                <div class="crm-version-note">{{ record.reason }}</div>
              </div>
              <div style="text-align: right;">
                <div class="crm-num">{{ currency(record.amount) }}</div>
                <div class="crm-version-note">{{ timeText(record.at) }}</div>
              </div>
            </div>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无退货记录。</p>
        </div>
      </section>

      <section class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">关联发票 <em>{{ order.invoiceCount }} 张</em></div>
          <button
            v-if="actions.invoice?.visible"
            class="crm-btn small"
            type="button"
            @click="emit('invoice')"
          >
            调整关联
          </button>
        </div>
        <div class="crm-card-body">
          <div v-if="order.invoices?.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 520px;">
              <thead>
                <tr>
                  <th>发票号</th>
                  <th>开票日期</th>
                  <th>到期日</th>
                  <th class="is-right">金额</th>
                  <th class="is-right">已收</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="invoice in order.invoices" :key="invoice.id">
                  <td class="crm-num">{{ invoice.no }}</td>
                  <td>{{ dateText(invoice.issuedAt) }}</td>
                  <td>{{ dateText(invoice.dueAt) }}</td>
                  <td class="is-right crm-num">{{ currency(invoice.amount) }}</td>
                  <td class="is-right crm-num">{{ currency(invoice.paidAmount) }}</td>
                  <td><StatusBadge kind="invoice" :value="invoice.status" /></td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">
            尚未关联销售发票，关联后可按发票回款状态跟踪订单回款。
          </p>
        </div>
      </section>

      <section v-if="order.contract || order.quote" class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">来源单据</div>
          <span class="crm-muted" style="font-size: 11px;">报价 / 合同转入追溯</span>
        </div>
        <div class="crm-card-body">
          <div class="crm-360-grid">
            <div v-if="order.quote" class="crm-360-card">
              <div class="crm-360-head">
                <strong>报价 {{ order.quote.no }}</strong>
                <StatusBadge kind="quote" :value="order.quote.status" />
              </div>
              <div class="crm-360-amount">{{ currency(order.quote.amount) }}</div>
              <p class="crm-muted" style="margin: 6px 0 0; font-size: 11.5px;">
                {{ order.quote.opportunityName || '未关联商机' }} · V{{ order.quote.version }}
              </p>
            </div>
            <div v-if="order.contract" class="crm-360-card">
              <div class="crm-360-head">
                <strong>合同 {{ order.contract.no }}</strong>
                <StatusBadge kind="contract" :value="order.contract.status" />
              </div>
              <div class="crm-360-amount">{{ currency(order.contract.amount) }}</div>
              <p class="crm-muted" style="margin: 6px 0 0; font-size: 11.5px;">
                付款条件 {{ order.contract.paymentTerms || '—' }} · 到期 {{ dateText(order.contract.endDate) }}
              </p>
            </div>
          </div>
        </div>
      </section>
    </template>
  </div>
</template>
