<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, dateTimeLocal } from '../../composables'
import { dateText, dateTimeText, money } from '../../format'
import {
  EDU_PERMISSIONS,
  FEE_TYPES,
  PAYMENT_CHANNELS,
  REFUND_TYPES,
  optionLabel
} from '../../constants'
import { billActionState } from '../../permissions'

const edu = useEdu()

const filters = reactive({
  studentNo: '',
  campusId: edu.filters.campusId,
  status: '',
  paymentStatus: ''
})
const state = reactive({ items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '' })
const detail = reactive({ open: false, loading: false, error: '', item: null })
const payDialog = reactive({ open: false, busy: false, error: '', item: null })
const payForm = reactive({})
const cancelDialog = reactive({ open: false, busy: false, error: '', item: null, reason: '' })

const columns = [
  { key: 'billNo', label: '账单号', width: '136px' },
  { key: 'studentName', label: '学生' },
  { key: 'term', label: '学期', width: '112px' },
  { key: 'payableAmount', label: '应收', width: '104px', align: 'right', mono: true },
  { key: 'paidAmount', label: '已收', width: '104px', align: 'right', mono: true },
  { key: 'arrearsAmount', label: '欠费', width: '104px', align: 'right', mono: true },
  { key: 'dueDate', label: '到期', width: '94px' },
  { key: 'status', label: '账单状态', width: '108px' },
  { key: 'actions', label: '操作', width: '104px' }
]

const stats = computed(() => ({
  total: state.total,
  payable: state.items.reduce((sum, item) => sum + (item.payableAmount || 0), 0),
  paid: state.items.reduce((sum, item) => sum + (item.paidAmount || 0), 0),
  arrears: state.items.reduce((sum, item) => sum + (item.arrearsAmount || 0), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.bills({
      term: edu.filters.term,
      campusId: filters.campusId,
      studentNo: filters.studentNo,
      status: filters.status,
      paymentStatus: filters.paymentStatus,
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ bills: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

async function openDetail(row) {
  detail.open = true
  detail.loading = true
  detail.error = ''
  detail.item = row
  try {
    detail.item = await edu.api.bill(row.billId)
  } catch (error) {
    detail.error = edu.describeError(error)
  } finally {
    detail.loading = false
  }
}

function openPay(bill) {
  const gate = billActionState(bill, edu.can).payment
  if (!gate.allowed) {
    edu.notify(gate.reason, 'error')
    return
  }
  payDialog.item = bill
  payDialog.error = ''
  Object.assign(payForm, {
    amount: bill.arrearsAmount ?? Math.max(0, bill.payableAmount - bill.paidAmount),
    channel: 'POS',
    channelTradeNo: '',
    operatorName: '收费员 · 陈露',
    paidAt: dateTimeLocal(),
    remark: ''
  })
  payDialog.open = true
}

async function submitPay() {
  if (!payForm.amount || Number(payForm.amount) <= 0) {
    payDialog.error = '收款金额必须大于 0'
    return
  }
  payDialog.busy = true
  payDialog.error = ''
  try {
    const result = await edu.api.createPayment({
      billId: payDialog.item.billId,
      amount: Number(payForm.amount),
      channel: payForm.channel,
      channelTradeNo: payForm.channelTradeNo,
      operatorName: payForm.operatorName,
      paidAt: payForm.paidAt ? new Date(payForm.paidAt).toISOString() : undefined,
      remark: payForm.remark
    })
    edu.notify(`收款成功：${money(result.amount)}，账单状态 ${result.billStatus}`)
    payDialog.open = false
    await load()
    if (detail.open) {
      await openDetail({ billId: detail.item.billId })
    }
  } catch (error) {
    payDialog.error = edu.describeError(error)
  } finally {
    payDialog.busy = false
  }
}

async function recalculate(bill) {
  const gate = billActionState(bill, edu.can).recalculate
  if (!gate.allowed) {
    edu.notify(gate.reason, 'error')
    return
  }
  try {
    await edu.api.recalculateBill(bill.billId)
    edu.notify('账单已按已审批减免重算')
    await load()
    if (detail.open) {
      await openDetail({ billId: detail.item.billId })
    }
  } catch (error) {
    edu.failToast(error)
  }
}

function openCancel(bill) {
  const gate = billActionState(bill, edu.can).cancel
  if (!gate.allowed) {
    edu.notify(gate.reason, 'error')
    return
  }
  cancelDialog.item = bill
  cancelDialog.reason = ''
  cancelDialog.error = ''
  cancelDialog.open = true
}

async function submitCancel() {
  if (!cancelDialog.reason) {
    cancelDialog.error = '请填写作废原因'
    return
  }
  cancelDialog.busy = true
  cancelDialog.error = ''
  try {
    await edu.api.cancelBill(cancelDialog.item.billId, cancelDialog.reason)
    edu.notify('账单已作废')
    cancelDialog.open = false
    detail.open = false
    await load()
  } catch (error) {
    cancelDialog.error = edu.describeError(error)
  } finally {
    cancelDialog.busy = false
  }
}

function changePage(page) {
  state.page = page
  load()
}

onMounted(load)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="账单数" :value="stats.total" hint="当前筛选" />
      <StatTile label="应收（本页）" :value="money(stats.payable, 2)" hint="减免后应收" />
      <StatTile label="已收（本页）" :value="money(stats.paid, 2)" hint="成功缴费合计" />
      <StatTile label="欠费（本页）" :value="money(stats.arrears, 2)" hint="应收 − 已收" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>学号</label>
        <input v-model="filters.studentNo" class="edu-input" placeholder="支持前缀匹配" @keyup.enter="state.page = 1; load()" />
      </div>
      <div class="edu-field">
        <label>校区</label>
        <select v-model="filters.campusId" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部校区</option>
          <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>账单状态</label>
        <select v-model="filters.status" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部状态</option>
          <option value="ISSUED">已出账</option>
          <option value="PARTIALLY_PAID">部分缴费</option>
          <option value="PAID">已缴清</option>
          <option value="OVERDUE">已逾期</option>
          <option value="PARTIALLY_REFUNDED">部分退费</option>
          <option value="REFUNDED">已退费</option>
          <option value="CANCELLED">已作废</option>
        </select>
      </div>
      <div class="edu-field">
        <label>缴费状态</label>
        <select v-model="filters.paymentStatus" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部</option>
          <option value="UNPAID">未缴</option>
          <option value="PARTIALLY_PAID">部分缴费</option>
          <option value="PAID">已缴清</option>
          <option value="PARTIALLY_REFUNDED">部分退费</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">查询</button>
      <button class="edu-btn is-ghost" type="button" @click="edu.navigate('finance-payment')">收费台</button>
      <button class="edu-btn is-ghost" type="button" @click="edu.navigate('finance-bill-batch')">学期出账</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>账单台账</h2><p>账单、缴费、减免与退费同屏核对；已缴费账单禁止作废</p></div>
        <span class="edu-tag">{{ state.total }} 张</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="billId"
          :loading="state.loading"
          clickable
          dense
          empty-text="当前条件下没有账单"
          empty-hint="通过「学期出账」批量生成，或先配置收费项目。"
          @row-click="openDetail"
        >
          <template #cell-billNo="{ row }"><span class="edu-num">{{ row.billNo }}</span></template>
          <template #cell-studentName="{ row }">
            <div><strong>{{ row.studentName || row.studentNo || '招生考生' }}</strong></div>
            <div class="edu-hint">{{ row.studentNo || row.applicantRef }}</div>
          </template>
          <template #cell-payableAmount="{ row }">{{ money(row.payableAmount) }}</template>
          <template #cell-paidAmount="{ row }">{{ money(row.paidAmount) }}</template>
          <template #cell-arrearsAmount="{ row }">
            <span :class="{ 'edu-danger-text': row.arrearsAmount > 0 }">{{ money(row.arrearsAmount) }}</span>
          </template>
          <template #cell-dueDate="{ row }">{{ dateText(row.dueDate) }}</template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-actions="{ row }">
            <div class="edu-actions" @click.stop>
              <button class="edu-btn is-text is-small" type="button" @click="openDetail(row)">明细</button>
              <button
                v-if="billActionState(row, edu.can).payment.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openPay(row)"
              >收款</button>
            </div>
          </template>
        </DataTable>
        <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
      </div>
    </section>

    <ModalDialog
      :open="detail.open"
      title="账单明细"
      :subtitle="detail.item?.billNo || ''"
      width="860px"
      hide-footer
      @close="detail.open = false"
    >
      <div v-if="detail.error" class="edu-note is-danger">{{ detail.error }}</div>
      <div v-else-if="detail.loading" class="edu-loading"><span class="edu-spin"></span>加载账单与流水…</div>
      <template v-else-if="detail.item">
        <div class="edu-detail-head">
          <div>
            <div class="edu-detail-title">{{ detail.item.studentName || detail.item.studentNo }}</div>
            <div class="edu-detail-sub">
              {{ detail.item.term }} · {{ detail.item.sourceType }} · 到期 {{ dateText(detail.item.dueDate) }}
            </div>
          </div>
          <div class="edu-inline">
            <StatusPill :status="detail.item.status" />
            <StatusPill :status="detail.item.paymentStatus" />
          </div>
        </div>

        <div class="edu-stats" style="margin-bottom: 12px;">
          <StatTile label="账单总额" :value="money(detail.item.totalAmount, 2)" />
          <StatTile label="减免" :value="money(detail.item.reductionAmount, 2)" tone="brass" />
          <StatTile label="应收" :value="money(detail.item.payableAmount, 2)" />
          <StatTile label="已收 / 已退" :value="`${money(detail.item.paidAmount, 2)} / ${money(detail.item.refundedAmount, 2)}`" tone="accent" />
        </div>

        <div class="edu-section-title">账单明细</div>
        <div class="edu-table-scroll">
          <table class="edu-table is-dense">
            <thead><tr><th>行号</th><th>收费项目</th><th>类型</th><th>数量</th><th>单价</th><th>金额</th><th>减免</th><th>应收</th></tr></thead>
            <tbody>
              <tr v-for="line in detail.item.lines" :key="line.billLineId">
                <td class="is-mono">{{ line.lineNo }}</td>
                <td>{{ line.itemName }}</td>
                <td>{{ optionLabel(FEE_TYPES, line.feeType) }}</td>
                <td class="is-mono">{{ line.quantity }}</td>
                <td class="is-mono">{{ money(line.unitPrice) }}</td>
                <td class="is-mono">{{ money(line.amount) }}</td>
                <td class="is-mono">{{ money(line.reductionAmount) }}</td>
                <td class="is-mono">{{ money(line.payableAmount) }}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="edu-grid-2" style="margin-top: 14px;">
          <div>
            <div class="edu-section-title">缴费流水</div>
            <div v-if="!detail.item.payments?.length" class="edu-hint">暂无缴费。</div>
            <div v-else class="edu-timeline">
              <div v-for="payment in detail.item.payments" :key="payment.paymentId" class="edu-timeline-item" :class="{ 'is-warn': payment.status === 'FAILED' }">
                <div class="edu-timeline-title">
                  <strong>{{ money(payment.amount) }}</strong>
                  <span>{{ optionLabel(PAYMENT_CHANNELS, payment.channel) }}</span>
                  <StatusPill :status="payment.status" />
                </div>
                <div class="edu-timeline-meta">{{ dateTimeText(payment.paidAt) }} · {{ payment.paymentNo }}</div>
                <div v-if="payment.failReason" class="edu-timeline-body">{{ payment.failReason }}</div>
                <div v-if="payment.receiptNo" class="edu-timeline-body">票据 {{ payment.receiptNo }} · {{ payment.receiptStatus }}</div>
              </div>
            </div>
          </div>
          <div>
            <div class="edu-section-title">减免与退费</div>
            <div v-if="!detail.item.reductions?.length && !detail.item.refunds?.length" class="edu-hint">暂无减免或退费。</div>
            <div v-else class="edu-timeline">
              <div v-for="item in detail.item.reductions" :key="item.reductionId" class="edu-timeline-item">
                <div class="edu-timeline-title">
                  <strong>减免 {{ money(item.amount) }}</strong>
                  <StatusPill :status="item.status" />
                </div>
                <div class="edu-timeline-meta">{{ item.reductionNo }} · {{ item.reductionType }}</div>
                <div class="edu-timeline-body">{{ item.reason }}</div>
              </div>
              <div v-for="item in detail.item.refunds" :key="item.refundId" class="edu-timeline-item is-warn">
                <div class="edu-timeline-title">
                  <strong>退费 {{ money(item.refundAmount) }}</strong>
                  <StatusPill :status="item.status" />
                </div>
                <div class="edu-timeline-meta">{{ item.refundNo }} · {{ optionLabel(REFUND_TYPES, item.refundType) }}</div>
                <div class="edu-timeline-body">{{ item.reason }}</div>
              </div>
            </div>
          </div>
        </div>

        <div class="edu-drawer-actions">
          <button
            v-if="billActionState(detail.item, edu.can).payment.allowed"
            class="edu-btn is-primary is-small"
            type="button"
            @click="openPay(detail.item)"
          >收款</button>
          <button
            v-if="billActionState(detail.item, edu.can).recalculate.allowed"
            class="edu-btn is-ghost is-small"
            type="button"
            @click="recalculate(detail.item)"
          >按减免重算</button>
          <button
            v-if="billActionState(detail.item, edu.can).cancel.allowed"
            class="edu-btn is-danger is-small"
            type="button"
            @click="openCancel(detail.item)"
          >作废账单</button>
          <button class="edu-btn is-ghost is-small" type="button" @click="edu.navigate('finance-refunds')">退费申请</button>
          <span class="edu-hint">账单版本 v{{ detail.item.version }} · AR 同步 {{ detail.item.arSyncStatus }}</span>
        </div>
      </template>
    </ModalDialog>

    <ModalDialog
      :open="payDialog.open"
      title="窗口收款"
      :subtitle="payDialog.item ? `${payDialog.item.billNo} · 应收 ${money(payDialog.item.payableAmount, 2)}` : ''"
      width="560px"
      :busy="payDialog.busy"
      confirm-text="确认收款"
      @close="payDialog.open = false"
      @confirm="submitPay"
    >
      <div v-if="payDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ payDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>收款金额</label>
          <input v-model.number="payForm.amount" class="edu-input" type="number" min="0.01" step="0.01" />
          <span class="edu-hint">不得超过应收余额；超缴由服务端拒绝。</span>
        </div>
        <div class="edu-field">
          <label>收款渠道</label>
          <select v-model="payForm.channel" class="edu-select">
            <option v-for="item in PAYMENT_CHANNELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>渠道流水号</label>
          <input v-model="payForm.channelTradeNo" class="edu-input" placeholder="POS / 转账凭证号，重复将被拒绝" />
        </div>
        <div class="edu-field">
          <label>收款时间</label>
          <input v-model="payForm.paidAt" class="edu-input" type="datetime-local" />
        </div>
        <div class="edu-field is-span-2">
          <label>备注</label>
          <input v-model="payForm.remark" class="edu-input" maxlength="200" />
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="cancelDialog.open"
      title="作废账单"
      :subtitle="cancelDialog.item?.billNo || ''"
      width="480px"
      :busy="cancelDialog.busy"
      confirm-text="确认作废"
      @close="cancelDialog.open = false"
      @confirm="submitCancel"
    >
      <div v-if="cancelDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ cancelDialog.error }}</div>
      <div class="edu-note is-warn">已产生成功缴费的账单不可作废；请先冲正缴费或走退费。</div>
      <div class="edu-field" style="margin-top: 10px;">
        <label>作废原因 <span class="edu-required">*</span></label>
        <textarea v-model="cancelDialog.reason" class="edu-textarea" maxlength="200"></textarea>
      </div>
    </ModalDialog>
  </div>
</template>
