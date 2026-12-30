<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu } from '../../composables'
import { dateTimeText, money } from '../../format'
import { INVOICE_TYPES, PAYMENT_CHANNELS, optionLabel } from '../../constants'
import { invoiceActionState } from '../../permissions'

const edu = useEdu()
const filters = reactive({ studentNo: '', receiptStatus: '' })
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '', invoiceMap: {}
})
const issueDialog = reactive({ open: false, busy: false, error: '', item: null })
const issueForm = reactive({ invoiceType: 'FINANCIAL_RECEIPT', invoiceNo: '', buyerName: '' })
const flushDialog = reactive({ open: false, busy: false, error: '', item: null, reason: '' })
const manualDialog = reactive({ open: false, busy: false, error: '', item: null, receiptNo: '' })

const columns = [
  { key: 'paymentNo', label: '缴费流水', width: '136px' },
  { key: 'studentNo', label: '学号', width: '122px' },
  { key: 'amount', label: '金额', width: '104px', align: 'right', mono: true },
  { key: 'channel', label: '渠道', width: '94px' },
  { key: 'paidAt', label: '缴费时间', width: '138px' },
  { key: 'receiptNo', label: '票据号', width: '118px' },
  { key: 'receiptStatus', label: '票据状态', width: '100px' },
  { key: 'actions', label: '操作', width: '160px' }
]

const filteredItems = computed(() => state.items.filter(item =>
  (!filters.receiptStatus || (item.receiptStatus || 'NONE') === filters.receiptStatus)
))
const stats = computed(() => ({
  total: state.total,
  issued: state.items.filter(item => item.receiptStatus === 'ISSUED').length,
  none: state.items.filter(item => !item.receiptStatus || item.receiptStatus === 'NONE').length,
  amount: state.items.filter(item => item.status === 'SUCCESS').reduce((sum, item) => sum + (item.amount || 0), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.payments({
      studentNo: filters.studentNo,
      status: 'SUCCESS',
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ payments: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function openIssue(row) {
  issueDialog.item = row
  issueForm.invoiceType = 'FINANCIAL_RECEIPT'
  issueForm.invoiceNo = ''
  issueForm.buyerName = ''
  issueDialog.error = ''
  issueDialog.open = true
}

async function submitIssue() {
  issueDialog.busy = true
  issueDialog.error = ''
  try {
    const invoice = await edu.api.createInvoice({
      paymentId: issueDialog.item.paymentId,
      invoiceType: issueForm.invoiceType,
      invoiceNo: issueForm.invoiceNo || undefined,
      buyerName: issueForm.buyerName || undefined
    })
    state.invoiceMap = { ...state.invoiceMap, [issueDialog.item.paymentId]: invoice.invoiceId }
    edu.notify(`票据已开立：${invoice.invoiceNo}`)
    issueDialog.open = false
    await load()
  } catch (error) {
    issueDialog.error = edu.describeError(error)
  } finally {
    issueDialog.busy = false
  }
}

function openFlush(row) {
  flushDialog.item = row
  flushDialog.reason = ''
  flushDialog.error = ''
  flushDialog.open = true
}

async function submitFlush() {
  const invoiceId = state.invoiceMap[flushDialog.item.paymentId]
  if (!invoiceId) {
    flushDialog.error = '仅支持红冲本页刚开立的票据；已开票票据请从退费流程发起红冲'
    return
  }
  if (!flushDialog.reason) {
    flushDialog.error = '请填写红冲原因'
    return
  }
  flushDialog.busy = true
  flushDialog.error = ''
  try {
    await edu.api.redFlushInvoice(invoiceId, flushDialog.reason)
    edu.notify('票据已红冲，缴费流水同步标记')
    flushDialog.open = false
    await load()
  } catch (error) {
    flushDialog.error = edu.describeError(error)
  } finally {
    flushDialog.busy = false
  }
}

function openManual(row) {
  manualDialog.item = row
  manualDialog.receiptNo = ''
  manualDialog.error = ''
  manualDialog.open = true
}

async function submitManual() {
  if (!manualDialog.receiptNo) {
    manualDialog.error = '请填写手工票号'
    return
  }
  manualDialog.busy = true
  manualDialog.error = ''
  try {
    await edu.api.recordPaymentReceipt(manualDialog.item.paymentId, {
      receiptNo: manualDialog.receiptNo,
      receiptType: 'FINANCIAL_RECEIPT'
    })
    edu.notify('手工票号已补录')
    manualDialog.open = false
    await load()
  } catch (error) {
    manualDialog.error = edu.describeError(error)
  } finally {
    manualDialog.busy = false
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
      <StatTile label="缴费流水" :value="stats.total" hint="成功缴费" />
      <StatTile label="已开票（本页）" :value="stats.issued" hint="财政票据 / 增值税" tone="brass" />
      <StatTile label="待开票（本页）" :value="stats.none" hint="可开票或补录票号" />
      <StatTile label="缴费金额（本页）" :value="money(stats.amount, 2)" hint="成功流水合计" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>学号</label>
        <input v-model="filters.studentNo" class="edu-input" placeholder="前缀匹配" @keyup.enter="state.page = 1; load()" />
      </div>
      <div class="edu-field">
        <label>票据状态</label>
        <select v-model="filters.receiptStatus" class="edu-select">
          <option value="">全部</option>
          <option value="NONE">未开票</option>
          <option value="MANUAL">手工票号</option>
          <option value="ISSUED">已开票</option>
          <option value="RED_FLUSHED">已红冲</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">查询</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>票据中心</h2><p>按缴费流水开票；连接器不可用时降级为手工票号登记</p></div>
        <span class="edu-tag">{{ filteredItems.length }} 条</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="filteredItems"
          row-key="paymentId"
          :loading="state.loading"
          dense
          empty-text="当前条件下没有缴费流水"
          empty-hint="先完成收费，再开票或补录票号。"
        >
          <template #cell-paymentNo="{ row }"><span class="edu-num">{{ row.paymentNo }}</span></template>
          <template #cell-studentNo="{ row }"><span class="edu-num">{{ row.studentNo || '—' }}</span></template>
          <template #cell-amount="{ row }">{{ money(row.amount, 2) }}</template>
          <template #cell-channel="{ row }">{{ optionLabel(PAYMENT_CHANNELS, row.channel) }}</template>
          <template #cell-paidAt="{ row }">{{ dateTimeText(row.paidAt) }}</template>
          <template #cell-receiptNo="{ row }">{{ row.receiptNo || '—' }}</template>
          <template #cell-receiptStatus="{ row }"><StatusPill :status="row.receiptStatus || 'NONE'" /></template>
          <template #cell-actions="{ row }">
            <div class="edu-actions">
              <button
                v-if="invoiceActionState(row, edu.can).issue.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openIssue(row)"
              >开票</button>
              <button
                v-if="invoiceActionState(row, edu.can).redFlush.allowed && state.invoiceMap[row.paymentId]"
                class="edu-btn is-text is-small"
                type="button"
                @click="openFlush(row)"
              >红冲</button>
              <button
                v-if="(!row.receiptStatus || row.receiptStatus === 'NONE') && edu.can('fin:education:write')"
                class="edu-btn is-text is-small"
                type="button"
                @click="openManual(row)"
              >补录票号</button>
            </div>
          </template>
        </DataTable>
        <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
      </div>
    </section>

    <ModalDialog
      :open="issueDialog.open"
      title="开立票据"
      :subtitle="issueDialog.item?.paymentNo || ''"
      width="540px"
      :busy="issueDialog.busy"
      confirm-text="确认开票"
      @close="issueDialog.open = false"
      @confirm="submitIssue"
    >
      <div v-if="issueDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ issueDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field is-span-2">
          <label>票据类型</label>
          <select v-model="issueForm.invoiceType" class="edu-select">
            <option v-for="item in INVOICE_TYPES.filter(entry => entry.value !== 'NONE')" :key="item.value" :value="item.value">
              {{ item.label }}
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>票据号</label>
          <input v-model="issueForm.invoiceNo" class="edu-input" placeholder="留空由票据服务生成" />
        </div>
        <div class="edu-field">
          <label>购方名称</label>
          <input v-model="issueForm.buyerName" class="edu-input" maxlength="128" />
        </div>
      </div>
      <div class="edu-note" style="margin-top: 10px;">
        开票成功后缴费流水票据状态置为已开票；红冲需关联原票据。
      </div>
    </ModalDialog>

    <ModalDialog
      :open="flushDialog.open"
      title="红冲票据"
      :subtitle="flushDialog.item?.receiptNo || ''"
      width="480px"
      :busy="flushDialog.busy"
      confirm-text="确认红冲"
      @close="flushDialog.open = false"
      @confirm="submitFlush"
    >
      <div v-if="flushDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ flushDialog.error }}</div>
      <div class="edu-note is-warn">红冲不改变缴费金额与账单状态；资金退回请走退费流程。</div>
      <div class="edu-field" style="margin-top: 10px;">
        <label>红冲原因 <span class="edu-required">*</span></label>
        <textarea v-model="flushDialog.reason" class="edu-textarea" maxlength="200"></textarea>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="manualDialog.open"
      title="补录手工票号"
      :subtitle="manualDialog.item?.paymentNo || ''"
      width="480px"
      :busy="manualDialog.busy"
      confirm-text="保存票号"
      @close="manualDialog.open = false"
      @confirm="submitManual"
    >
      <div v-if="manualDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ manualDialog.error }}</div>
      <div class="edu-note">票据连接器不可用时，由收费员记录纸质票据号，状态标记为手工票号。</div>
      <div class="edu-field" style="margin-top: 10px;">
        <label>票据号 <span class="edu-required">*</span></label>
        <input v-model="manualDialog.receiptNo" class="edu-input" />
      </div>
    </ModalDialog>
  </div>
</template>
