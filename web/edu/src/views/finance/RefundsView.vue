<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, dateLocal, dateTimeLocal } from '../../composables'
import { dateText, money } from '../../format'
import {
  EDU_PERMISSIONS,
  REFUND_CALC_MODES,
  REFUND_TYPES,
  optionLabel
} from '../../constants'
import { refundActionState } from '../../permissions'

const edu = useEdu()
const canRefund = computed(() => edu.can(EDU_PERMISSIONS.FIN_REFUND))

const filters = reactive({ status: '' })
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '', bills: []
})
const createDialog = reactive({ open: false, busy: false, error: '', quoting: false, quote: null })
const form = reactive({})
const approveDialog = reactive({ open: false, busy: false, error: '', item: null })
const approveForm = reactive({ decision: 'APPROVED', comment: '' })
const paidDialog = reactive({ open: false, busy: false, error: '', item: null })
const paidForm = reactive({ voucherNo: '', paidAt: dateTimeLocal(), invoiceAction: 'NONE' })

const columns = [
  { key: 'refundNo', label: '退费单号', width: '136px' },
  { key: 'studentName', label: '学生' },
  { key: 'refundType', label: '退费类型', width: '96px' },
  { key: 'baseAmount', label: '缴费基数', width: '108px', align: 'right', mono: true },
  { key: 'refundAmount', label: '退费金额', width: '108px', align: 'right', mono: true },
  { key: 'calcMode', label: '计算方式', width: '106px' },
  { key: 'effectiveDate', label: '生效日期', width: '96px' },
  { key: 'status', label: '状态', width: '104px' },
  { key: 'actions', label: '操作', width: '130px' }
]

const billMap = computed(() => Object.fromEntries(state.bills.map(item => [item.billId, item])))
const refundableBills = computed(() => state.bills.filter(item =>
  item.paidAmount > 0 && !['CANCELLED', 'REFUNDED'].includes(item.status)
))
const stats = computed(() => ({
  total: state.total,
  pending: state.items.filter(item => item.status === 'PENDING_APPROVAL').length,
  approved: state.items.filter(item => item.status === 'APPROVED').length,
  paid: state.items.filter(item => item.status === 'PAID').reduce((sum, item) => sum + (item.refundAmount || 0), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [refunds, bills] = await Promise.all([
      edu.api.refunds({
        term: edu.filters.term,
        status: filters.status,
        page: state.page,
        size: state.size
      }),
      edu.api.bills({ term: edu.filters.term, size: 100 })
    ])
    Object.assign(state, refunds)
    state.bills = bills.items
    edu.absorb({ refunds: refunds.items, bills: bills.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function resetForm() {
  const bill = refundableBills.value[0]
  Object.assign(form, {
    billId: bill?.billId || '',
    refundType: 'WITHDRAW',
    calcMode: 'BY_TERM_RATIO',
    effectiveDate: dateLocal(0),
    termStartDate: '',
    totalHours: 320,
    consumedHours: 0,
    customAmount: 0,
    payeeChannel: 'ORIGINAL',
    payeeAccount: '',
    invoiceAction: 'NONE',
    reason: ''
  })
  createDialog.quote = null
  createDialog.error = ''
}

function openCreate() {
  resetForm()
  createDialog.open = true
}

function changeBill() {
  const bill = billMap.value[form.billId]
  if (bill) {
    form.originalPaymentId = ''
    createDialog.quote = null
  }
}

async function quote() {
  const required = ['billId', 'refundType', 'calcMode', 'effectiveDate']
  const missing = required.filter(key => !form[key])
  if (missing.length) {
    createDialog.error = `请填写：${missing.join('、')}`
    return
  }
  createDialog.quoting = true
  createDialog.error = ''
  try {
    createDialog.quote = await edu.api.quoteRefund({
      billId: form.billId,
      refundType: form.refundType,
      calcMode: form.calcMode,
      effectiveDate: form.effectiveDate,
      termStartDate: form.termStartDate || undefined,
      totalHours: Number(form.totalHours),
      consumedHours: Number(form.consumedHours),
      customAmount: Number(form.customAmount)
    })
  } catch (error) {
    createDialog.error = edu.describeError(error)
  } finally {
    createDialog.quoting = false
  }
}

async function submit() {
  if (!form.reason) {
    createDialog.error = '请填写退费原因'
    return
  }
  if (!createDialog.quote) {
    createDialog.error = '请先试算退费金额'
    return
  }
  if (createDialog.quote.refundAmount <= 0) {
    createDialog.error = '试算可退金额为 0，不能提交'
    return
  }
  createDialog.busy = true
  createDialog.error = ''
  try {
    const created = await edu.api.createRefund({
      ...form,
      totalHours: Number(form.totalHours),
      consumedHours: Number(form.consumedHours),
      customAmount: Number(form.customAmount),
      expectedRefundAmount: createDialog.quote.refundAmount
    })
    edu.notify(`退费单 ${created.refundNo} 已提交审批，试算可退 ${money(created.refundAmount, 2)}`)
    createDialog.open = false
    await load()
  } catch (error) {
    createDialog.error = edu.describeError(error)
  } finally {
    createDialog.busy = false
  }
}

function openApprove(row) {
  approveDialog.item = row
  approveForm.decision = 'APPROVED'
  approveForm.comment = ''
  approveDialog.error = ''
  approveDialog.open = true
}

async function submitApprove() {
  approveDialog.busy = true
  approveDialog.error = ''
  try {
    await edu.api.approveRefund(approveDialog.item.refundId, approveForm)
    edu.notify(approveForm.decision === 'APPROVED' ? '退费单已批准，待确认退回' : '退费单已驳回')
    approveDialog.open = false
    await load()
  } catch (error) {
    approveDialog.error = edu.describeError(error)
  } finally {
    approveDialog.busy = false
  }
}

function openPaid(row) {
  paidDialog.item = row
  paidForm.voucherNo = ''
  paidForm.paidAt = dateTimeLocal()
  paidForm.invoiceAction = row.invoiceAction || 'NONE'
  paidDialog.error = ''
  paidDialog.open = true
}

async function submitPaid() {
  if (!paidForm.voucherNo) {
    paidDialog.error = '请填写退款凭证号'
    return
  }
  paidDialog.busy = true
  paidDialog.error = ''
  try {
    await edu.api.confirmRefundPaid(paidDialog.item.refundId, {
      voucherNo: paidForm.voucherNo,
      paidAt: paidForm.paidAt ? new Date(paidForm.paidAt).toISOString() : new Date().toISOString(),
      invoiceAction: paidForm.invoiceAction
    })
    edu.notify('退款已确认，账单已回写退费金额')
    paidDialog.open = false
    await load()
  } catch (error) {
    paidDialog.error = edu.describeError(error)
  } finally {
    paidDialog.busy = false
  }
}

async function retry(row) {
  try {
    await edu.api.retryRefund(row.refundId)
    edu.notify('退费重试成功')
    await load()
  } catch (error) {
    edu.failToast(error)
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
      <StatTile label="退费单" :value="stats.total" hint="当前学期" />
      <StatTile label="待审批" :value="stats.pending" hint="审批前不产生资金动作" tone="brass" />
      <StatTile label="待退回" :value="stats.approved" hint="已批准待确认" />
      <StatTile label="已退金额" :value="money(stats.paid, 2)" hint="本页累计" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>学期</label>
        <span class="edu-tag is-pine">{{ edu.filters.term }}</span>
      </div>
      <div class="edu-field">
        <label>状态</label>
        <select v-model="filters.status" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部状态</option>
          <option value="PENDING_APPROVAL">待审批</option>
          <option value="APPROVED">已批准</option>
          <option value="PAID">已退回</option>
          <option value="FAILED">退回失败</option>
          <option value="REJECTED">已驳回</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">查询</button>
      <button v-if="canRefund" class="edu-btn is-primary" type="button" @click="openCreate">发起退费</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>退费与审批</h2><p>先试算后申请；审批与确认退回分离，票据红冲随退款动作执行</p></div>
        <span class="edu-tag">{{ state.total }} 条</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="refundId"
          :loading="state.loading"
          dense
          empty-text="当前学期没有退费单"
          empty-hint="选择已缴费账单发起退费试算。"
        >
          <template #cell-refundNo="{ row }"><span class="edu-num">{{ row.refundNo }}</span></template>
          <template #cell-studentName="{ row }">
            <div><strong>{{ billMap[row.billId]?.studentName || row.studentNo }}</strong></div>
            <div class="edu-hint">{{ row.studentNo }} · {{ row.billId }}</div>
          </template>
          <template #cell-refundType="{ row }">{{ optionLabel(REFUND_TYPES, row.refundType) }}</template>
          <template #cell-baseAmount="{ row }">{{ money(row.baseAmount, 2) }}</template>
          <template #cell-refundAmount="{ row }">
            <strong class="edu-num">{{ money(row.refundAmount, 2) }}</strong>
            <div class="edu-hint">扣 {{ money(row.deductedAmount, 2) }}</div>
          </template>
          <template #cell-calcMode="{ row }">{{ optionLabel(REFUND_CALC_MODES, row.calcMode) }}</template>
          <template #cell-effectiveDate="{ row }">{{ dateText(row.effectiveDate) }}</template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-actions="{ row }">
            <div class="edu-actions">
              <button
                v-if="refundActionState(row, edu.can).approve.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openApprove(row)"
              >审批</button>
              <button
                v-if="refundActionState(row, edu.can).confirmPaid.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openPaid(row)"
              >确认退回</button>
              <button
                v-if="refundActionState(row, edu.can).retry.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="retry(row)"
              >重试</button>
            </div>
          </template>
        </DataTable>
        <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
      </div>
    </section>

    <ModalDialog
      :open="createDialog.open"
      title="发起退费"
      subtitle="选择已缴费账单，按课时或学期比例试算；退费金额以服务端试算为准。"
      width="780px"
      :busy="createDialog.busy"
      confirm-text="提交退费单"
      @close="createDialog.open = false"
      @confirm="submit"
    >
      <div v-if="createDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ createDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field is-span-2">
          <label>已缴费账单 <span class="edu-required">*</span></label>
          <select v-model="form.billId" class="edu-select" @change="changeBill">
            <option value="">请选择账单</option>
            <option v-for="bill in refundableBills" :key="bill.billId" :value="bill.billId">
              {{ bill.billNo }} · {{ bill.studentNo }} · 已缴 {{ money(bill.paidAmount, 2) }}
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>退费类型</label>
          <select v-model="form.refundType" class="edu-select">
            <option v-for="item in REFUND_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>计算方式</label>
          <select v-model="form.calcMode" class="edu-select">
            <option v-for="item in REFUND_CALC_MODES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>生效日期</label>
          <input v-model="form.effectiveDate" class="edu-input" type="date" />
        </div>
        <div v-if="form.calcMode === 'BY_TERM_RATIO'" class="edu-field">
          <label>学期开始日期</label>
          <input v-model="form.termStartDate" class="edu-input" type="date" />
        </div>
        <template v-if="form.calcMode === 'BY_COURSE_HOURS'">
          <div class="edu-field">
            <label>总课时</label>
            <input v-model.number="form.totalHours" class="edu-input" type="number" min="0" />
          </div>
          <div class="edu-field">
            <label>已消耗课时</label>
            <input v-model.number="form.consumedHours" class="edu-input" type="number" min="0" />
          </div>
        </template>
        <div v-if="form.calcMode === 'CUSTOM'" class="edu-field">
          <label>人工核定金额</label>
          <input v-model.number="form.customAmount" class="edu-input" type="number" min="0" step="0.01" />
        </div>
        <div class="edu-field">
          <label>退款去向</label>
          <select v-model="form.payeeChannel" class="edu-select">
            <option value="ORIGINAL">原路退回</option>
            <option value="BANK_TRANSFER">银行转账</option>
            <option value="CASH">现金</option>
          </select>
        </div>
        <div class="edu-field">
          <label>收款账号</label>
          <input v-model="form.payeeAccount" class="edu-input" placeholder="仅保存掩码" />
        </div>
        <div class="edu-field">
          <label>票据处理</label>
          <select v-model="form.invoiceAction" class="edu-select">
            <option value="NONE">不处理</option>
            <option value="RED_FLUSH">红冲原票据</option>
          </select>
        </div>
        <div class="edu-field is-span-2">
          <label>退费原因 <span class="edu-required">*</span></label>
          <textarea v-model="form.reason" class="edu-textarea" maxlength="300"></textarea>
        </div>
      </div>

      <div class="edu-actions" style="margin-top: 10px;">
        <button class="edu-btn is-ghost is-small" type="button" :disabled="createDialog.quoting" @click="quote">
          {{ createDialog.quoting ? '试算中…' : '退费试算' }}
        </button>
        <span class="edu-hint">试算不落库；提交时服务端以同一规则复算并校验可退余额。</span>
      </div>

      <div v-if="createDialog.quote" class="edu-note is-ok" style="margin-top: 10px;">
        <div>
          可退基数 {{ money(createDialog.quote.baseAmount, 2) }}，
          比例 {{ (createDialog.quote.refundRatio * 100).toFixed(1) }}%，
          应退 <strong>{{ money(createDialog.quote.refundAmount, 2) }}</strong>，
          扣减 {{ money(createDialog.quote.deductedAmount, 2) }}；
          尾差 {{ money(createDialog.quote.tailDiff, 2) }}。
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="approveDialog.open"
      title="审批退费"
      :subtitle="approveDialog.item?.refundNo || ''"
      width="500px"
      :busy="approveDialog.busy"
      confirm-text="提交审批"
      @close="approveDialog.open = false"
      @confirm="submitApprove"
    >
      <div v-if="approveDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ approveDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field is-span-2">
          <label>审批结论</label>
          <select v-model="approveForm.decision" class="edu-select">
            <option value="APPROVED">批准</option>
            <option value="REJECTED">驳回</option>
          </select>
        </div>
        <div class="edu-field is-span-2">
          <label>审批意见</label>
          <textarea v-model="approveForm.comment" class="edu-textarea" maxlength="200"></textarea>
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="paidDialog.open"
      title="确认退款"
      :subtitle="paidDialog.item?.refundNo || ''"
      width="540px"
      :busy="paidDialog.busy"
      confirm-text="确认已退回"
      @close="paidDialog.open = false"
      @confirm="submitPaid"
    >
      <div v-if="paidDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ paidDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>退款凭证号 <span class="edu-required">*</span></label>
          <input v-model="paidForm.voucherNo" class="edu-input" />
        </div>
        <div class="edu-field">
          <label>退款时间</label>
          <input v-model="paidForm.paidAt" class="edu-input" type="datetime-local" />
        </div>
        <div class="edu-field is-span-2">
          <label>票据处理</label>
          <select v-model="paidForm.invoiceAction" class="edu-select">
            <option value="NONE">不处理</option>
            <option value="RED_FLUSH">红冲原票据</option>
          </select>
        </div>
      </div>
      <div class="edu-note is-warn" style="margin-top: 10px;">
        确认退回后账单退费金额累加，并按已收与已退重算账单状态；红冲失败不回滚资金动作。
      </div>
    </ModalDialog>
  </div>
</template>
