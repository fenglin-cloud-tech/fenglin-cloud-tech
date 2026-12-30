<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import { useEdu, dateTimeLocal } from '../../composables'
import { dateText, money } from '../../format'
import { PAYMENT_CHANNELS, REFUND_TYPES, optionLabel } from '../../constants'

const edu = useEdu()
const search = reactive({ studentNo: '', loading: false, error: '', searched: false })
const state = reactive({ bills: [], selectedId: '', payments: [] })
const payForm = reactive({
  amount: 0,
  channel: 'POS',
  channelTradeNo: '',
  operatorName: '收费员 · 陈露',
  paidAt: dateTimeLocal(),
  remark: ''
})
const result = reactive({ payment: null, error: '', busy: false, receiptNo: '', receiptBusy: false })

const selected = computed(() => state.bills.find(item => item.billId === state.selectedId) || null)
const outstanding = computed(() => selected.value
  ? Math.max(0, selected.value.payableAmount - selected.value.paidAmount)
  : 0)
const unpaidBills = computed(() => state.bills.filter(item =>
  !['CANCELLED', 'PAID', 'REFUNDED'].includes(item.status) && item.arrearsAmount > 0
))

async function searchBills() {
  if (!search.studentNo) {
    search.error = '请输入学号'
    return
  }
  search.loading = true
  search.error = ''
  result.payment = null
  try {
    const page = await edu.api.bills({ studentNo: search.studentNo, term: edu.filters.term, size: 50 })
    state.bills = page.items
    search.searched = true
    state.selectedId = unpaidBills.value[0]?.billId || page.items[0]?.billId || ''
    selectBill(state.selectedId)
  } catch (error) {
    search.error = edu.describeError(error)
  } finally {
    search.loading = false
  }
}

function selectBill(billId) {
  state.selectedId = billId
  result.payment = null
  result.error = ''
  payForm.amount = outstanding.value
}

async function submitPayment() {
  if (!selected.value) {
    result.error = '请选择账单'
    return
  }
  if (!payForm.amount || Number(payForm.amount) <= 0) {
    result.error = '收款金额必须大于 0'
    return
  }
  if (Number(payForm.amount) > outstanding.value + 0.00005) {
    result.error = `收款金额超过应收余额 ${money(outstanding.value)}`
    return
  }
  result.busy = true
  result.error = ''
  try {
    const payment = await edu.api.createPayment({
      billId: selected.value.billId,
      amount: Number(payForm.amount),
      channel: payForm.channel,
      channelTradeNo: payForm.channelTradeNo,
      operatorName: payForm.operatorName,
      paidAt: payForm.paidAt ? new Date(payForm.paidAt).toISOString() : undefined,
      remark: payForm.remark
    })
    result.payment = payment
    edu.notify(`收款成功：${money(payment.amount)} · ${payment.paymentNo}`)
    await searchBills()
    result.payment = payment
  } catch (error) {
    result.error = edu.describeError(error)
  } finally {
    result.busy = false
  }
}

async function recordReceipt() {
  if (!result.payment || !result.receiptNo) {
    return
  }
  result.receiptBusy = true
  try {
    await edu.api.recordPaymentReceipt(result.payment.paymentId, {
      receiptNo: result.receiptNo,
      receiptType: 'FINANCIAL_RECEIPT'
    })
    edu.notify(`票据号 ${result.receiptNo} 已补录`)
    result.receiptNo = ''
  } catch (error) {
    edu.failToast(error)
  } finally {
    result.receiptBusy = false
  }
}

async function loadRecentPayments() {
  try {
    const page = await edu.api.payments({ size: 5 })
    state.payments = page.items
  } catch {
    state.payments = []
  }
}

onMounted(loadRecentPayments)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="命中账单" :value="state.bills.length" hint="按学号与学期" />
      <StatTile label="待收账单" :value="unpaidBills.length" hint="未缴清且未作废" />
      <StatTile label="当前应收" :value="selected ? money(outstanding, 2) : '—'" hint="选中账单余额" tone="brass" />
      <StatTile label="最近流水" :value="state.payments.length" hint="最近 5 笔" tone="accent" />
    </div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>快速检索</h2><p>学号回车即查；窗口收费支持 POS、现金、转账与聚合支付</p></div>
      </div>
      <div class="edu-card-body">
        <div class="edu-inline" style="gap: 9px;">
          <input
            v-model="search.studentNo"
            class="edu-input"
            style="flex: 1; min-width: 240px; height: 38px; font-family: var(--edu-mono);"
            placeholder="输入学号，例如 2026YL010001"
            @keyup.enter="searchBills"
          />
          <button class="edu-btn is-primary" type="button" :disabled="search.loading" @click="searchBills">
            {{ search.loading ? '查询中…' : '查询账单' }}
          </button>
        </div>
        <div v-if="search.error" class="edu-note is-danger" style="margin-top: 9px;">{{ search.error }}</div>
        <div v-if="search.searched && !state.bills.length" class="edu-empty">
          <span class="edu-empty-mark">空</span>
          <div><strong>未找到该学号的账单</strong><p>确认学号与学期；尚未出账可前往「学期出账」。</p></div>
        </div>
      </div>
    </section>

    <div class="edu-grid-main">
      <section class="edu-card">
        <div class="edu-card-head">
          <div><h2>账单选择</h2><p>同一学生同学期多张账单可逐张收款</p></div>
          <span class="edu-tag">{{ state.bills.length }} 张</span>
        </div>
        <div class="edu-card-body is-flush">
          <div v-if="!state.bills.length" class="edu-empty">
            <span class="edu-empty-mark">空</span>
            <div><strong>先检索学生</strong><p>收款前请核对学号与账单号，避免错收。</p></div>
          </div>
          <table v-else class="edu-table">
            <thead>
              <tr><th>账单号</th><th>类型</th><th style="text-align: right;">应收</th><th style="text-align: right;">欠费</th><th>到期</th><th>状态</th></tr>
            </thead>
            <tbody>
              <tr
                v-for="bill in state.bills"
                :key="bill.billId"
                class="is-clickable"
                :class="{ 'is-selected': bill.billId === state.selectedId }"
                @click="selectBill(bill.billId)"
              >
                <td class="is-mono">{{ bill.billNo }}</td>
                <td>{{ bill.sourceType }}</td>
                <td class="is-mono" style="text-align: right;">{{ money(bill.payableAmount, 2) }}</td>
                <td class="is-mono" style="text-align: right;" :class="{ 'edu-danger-text': bill.arrearsAmount > 0 }">
                  {{ money(bill.arrearsAmount, 2) }}
                </td>
                <td>{{ dateText(bill.dueDate) }}</td>
                <td><StatusPill :status="bill.status" /></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <aside class="edu-stack">
        <section class="edu-card">
          <div class="edu-card-head">
            <div><h3>窗口收款</h3><p>{{ selected ? selected.billNo : '未选择账单' }}</p></div>
            <StatusPill v-if="selected" :status="selected.status" />
          </div>
          <div class="edu-card-body">
            <div v-if="!selected" class="edu-hint">检索并选择账单后收款。</div>
            <template v-else>
              <div class="edu-deflist">
                <div class="edu-deflist-row"><span>应收</span><strong>{{ money(selected.payableAmount, 2) }}</strong></div>
                <div class="edu-deflist-row"><span>已收</span><strong>{{ money(selected.paidAmount, 2) }}</strong></div>
                <div class="edu-deflist-row"><span>待收</span><strong class="edu-danger-text">{{ money(outstanding, 2) }}</strong></div>
              </div>
              <div class="edu-form-grid" style="margin-top: 10px;">
                <div class="edu-field">
                  <label>收款金额</label>
                  <input v-model.number="payForm.amount" class="edu-input" type="number" min="0.01" step="0.01" />
                </div>
                <div class="edu-field">
                  <label>渠道</label>
                  <select v-model="payForm.channel" class="edu-select">
                    <option v-for="item in PAYMENT_CHANNELS" :key="item.value" :value="item.value">{{ item.label }}</option>
                  </select>
                </div>
                <div class="edu-field is-span-2">
                  <label>渠道流水号</label>
                  <input v-model="payForm.channelTradeNo" class="edu-input" placeholder="POS 小票号 / 银行流水号" />
                </div>
                <div class="edu-field is-span-2">
                  <label>备注</label>
                  <input v-model="payForm.remark" class="edu-input" maxlength="200" />
                </div>
              </div>
              <div v-if="result.error" class="edu-note is-danger" style="margin-top: 9px;">{{ result.error }}</div>
              <button class="edu-btn is-primary" style="margin-top: 10px; width: 100%;" type="button" :disabled="result.busy" @click="submitPayment">
                {{ result.busy ? '收款中…' : `确认收款 ${money(payForm.amount, 2)}` }}
              </button>
            </template>
          </div>
        </section>

        <section v-if="result.payment" class="edu-card">
          <div class="edu-card-head"><div><h3>收款成功</h3><p>{{ result.payment.paymentNo }}</p></div></div>
          <div class="edu-card-body">
            <div class="edu-deflist">
              <div class="edu-deflist-row"><span>金额</span><strong>{{ money(result.payment.amount, 2) }}</strong></div>
              <div class="edu-deflist-row"><span>账单状态</span><strong>{{ result.payment.billStatus }}</strong></div>
              <div class="edu-deflist-row"><span>缴费状态</span><strong>{{ result.payment.paymentStatus }}</strong></div>
              <div class="edu-deflist-row"><span>票据状态</span><strong>{{ result.payment.receiptStatus }}</strong></div>
            </div>
            <div class="edu-form-grid" style="margin-top: 10px;">
              <div class="edu-field is-span-2">
                <label>手工票号补录</label>
                <div class="edu-inline">
                  <input v-model="result.receiptNo" class="edu-input" placeholder="财政票据号" style="flex: 1;" />
                  <button class="edu-btn is-ghost is-small" type="button" :disabled="result.receiptBusy || !result.receiptNo" @click="recordReceipt">
                    补录
                  </button>
                </div>
              </div>
            </div>
            <div class="edu-hint" style="margin-top: 8px;">打印小票由工作台打印服务接管；本页只返回票号与状态。</div>
          </div>
        </section>

        <section class="edu-card">
          <div class="edu-card-head"><div><h3>最近缴费</h3><p>跨学生最近 5 笔</p></div></div>
          <div class="edu-card-body">
            <div v-for="payment in state.payments" :key="payment.paymentId" class="edu-deflist-row">
              <span>{{ payment.studentNo || payment.billId }}</span>
              <strong>{{ money(payment.amount, 2) }} · {{ optionLabel(PAYMENT_CHANNELS, payment.channel) }}</strong>
            </div>
            <div v-if="!state.payments.length" class="edu-hint">暂无缴费流水。</div>
          </div>
        </section>
      </aside>
    </div>
  </div>
</template>
