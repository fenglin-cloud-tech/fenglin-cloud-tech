<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { PageHeader, formatDateTime } from '@fenglin/ui-admin'
import {
  talentApi,
  type TalentBankAccount,
  type TalentEmployeeListItem,
  type TalentPayBatch,
  type TalentPayItem,
  type TalentPayPeriod,
  type TalentPayrollRecord,
  type TalentPayslip,
} from '@fenglin/api-client'
import { describeError } from '@/utils/error'

const activeTab = ref('periods')

const itemTypeLabels: Record<string, string> = { EARNING: '收入', DEDUCTION: '扣款' }
const calcTypeLabels: Record<string, string> = { FIXED: '固定额', PERCENT: '比例' }
const periodStatusLabels: Record<string, string> = {
  DRAFT: '草稿',
  CALCULATED: '已核算',
  APPROVING: '审批中',
  APPROVED: '已审批',
  CLOSED: '已关闭',
}
const slipStatusLabels: Record<string, string> = {
  APPROVING: '审批中',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  PAID: '已发放',
}
const batchStatusLabels: Record<string, string> = {
  CREATED: '已创建',
  EXPORTED: '已导出',
  RECEIPT_REGISTERED: '回单完成',
  RECEIPT_PARTIAL: '部分失败',
}

function label(map: Record<string, string>, value?: string) {
  return (value && map[value]) || value || '-'
}

function money(value: number | undefined, masked?: boolean) {
  if (masked || value === undefined || value === null) return '—'
  return Number(value).toFixed(2)
}

// ---------- 薪资项 ----------
const items = ref<TalentPayItem[]>([])
const itemsLoading = ref(false)
const itemsError = ref('')
const itemDialogVisible = ref(false)
const itemSaving = ref(false)
const itemFormError = ref('')
const itemForm = reactive({
  item_code: '',
  item_name: '',
  item_type: 'EARNING',
  calc_type: 'FIXED',
  amount: '',
  taxable: true,
  sort_no: 0,
  remark: '',
})

async function loadItems() {
  itemsLoading.value = true
  itemsError.value = ''
  try {
    items.value = await talentApi.payroll.items()
  } catch (err) {
    itemsError.value = describeError(err)
  } finally {
    itemsLoading.value = false
  }
}

function openItemDialog() {
  Object.assign(itemForm, {
    item_code: '',
    item_name: '',
    item_type: 'EARNING',
    calc_type: 'FIXED',
    amount: '',
    taxable: true,
    sort_no: 0,
    remark: '',
  })
  itemFormError.value = ''
  itemDialogVisible.value = true
}

async function submitItem() {
  if (!itemForm.item_code.trim() || !itemForm.item_name.trim()) {
    itemFormError.value = '编码与名称不能为空'
    return
  }
  if (!itemForm.amount || Number.isNaN(Number(itemForm.amount))) {
    itemFormError.value = '金额/比例必须为数字'
    return
  }
  itemSaving.value = true
  itemFormError.value = ''
  try {
    await talentApi.payroll.createItem({
      item_code: itemForm.item_code.trim(),
      item_name: itemForm.item_name.trim(),
      item_type: itemForm.item_type as 'EARNING' | 'DEDUCTION',
      calc_type: itemForm.calc_type as 'FIXED' | 'PERCENT',
      amount: Number(itemForm.amount),
      taxable: itemForm.taxable,
      sort_no: Number(itemForm.sort_no) || 0,
      remark: itemForm.remark.trim() || undefined,
    })
    ElMessage.success('薪资项已创建')
    itemDialogVisible.value = false
    await loadItems()
  } catch (err) {
    itemFormError.value = describeError(err)
  } finally {
    itemSaving.value = false
  }
}

// ---------- 薪资周期 ----------
const periods = ref<TalentPayPeriod[]>([])
const periodTotal = ref(0)
const periodLoading = ref(false)
const periodError = ref('')
const periodQuery = reactive({ page: 1, size: 10 })
const periodDialogVisible = ref(false)
const periodSaving = ref(false)
const periodFormError = ref('')
const periodForm = reactive({ period_code: '', start_date: '', end_date: '', pay_date: '' })

async function loadPeriods() {
  periodLoading.value = true
  periodError.value = ''
  try {
    const page = await talentApi.payroll.periods({ page: periodQuery.page, size: periodQuery.size })
    periods.value = page.records
    periodTotal.value = page.total
  } catch (err) {
    periodError.value = describeError(err)
  } finally {
    periodLoading.value = false
  }
}

function openPeriodDialog() {
  Object.assign(periodForm, { period_code: '', start_date: '', end_date: '', pay_date: '' })
  periodFormError.value = ''
  periodDialogVisible.value = true
}

async function submitPeriod() {
  if (!periodForm.period_code.trim() || !periodForm.start_date || !periodForm.end_date) {
    periodFormError.value = '周期编码、开始与结束日期不能为空'
    return
  }
  periodSaving.value = true
  periodFormError.value = ''
  try {
    await talentApi.payroll.createPeriod({
      period_code: periodForm.period_code.trim(),
      start_date: periodForm.start_date,
      end_date: periodForm.end_date,
      pay_date: periodForm.pay_date || undefined,
    })
    ElMessage.success('薪资周期已创建')
    periodDialogVisible.value = false
    periodQuery.page = 1
    await loadPeriods()
  } catch (err) {
    periodFormError.value = describeError(err)
  } finally {
    periodSaving.value = false
  }
}

async function calculatePeriod(row: TalentPayPeriod) {
  try {
    await ElMessageBox.confirm(`确认核算周期 ${row.period_code}？将按当前薪资项重算全部在职员工。`, '核算确认', {
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    const result = await talentApi.payroll.calculate(row.id)
    ElMessage.success(`核算完成：${result.employee_count} 人，实发合计 ${money(result.net_total, result.amount_masked)}`)
    await loadPeriods()
    if (recordsVisible.value && activePeriod.value?.id === row.id) {
      await loadRecords()
    }
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

async function generateSlip(row: TalentPayPeriod) {
  try {
    await ElMessageBox.confirm(`确认为周期 ${row.period_code} 生成发放单并提交审批？`, '生成发放单', {
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    const result = await talentApi.payroll.submitSlip(row.id)
    ElMessage.success(`发放单已提交（${result.slip_status}）`)
    await Promise.all([loadPeriods(), loadSlips()])
    activeTab.value = 'slips'
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

// ---------- 周期明细 ----------
const recordsVisible = ref(false)
const recordsLoading = ref(false)
const recordsError = ref('')
const records = ref<TalentPayrollRecord[]>([])
const recordTotal = ref(0)
const recordsQuery = reactive({ page: 1, size: 10 })
const activePeriod = ref<TalentPayPeriod | null>(null)

function openRecords(row: TalentPayPeriod) {
  activePeriod.value = row
  recordsQuery.page = 1
  recordsVisible.value = true
  void loadRecords()
}

async function loadRecords() {
  if (!activePeriod.value) return
  recordsLoading.value = true
  recordsError.value = ''
  try {
    const page = await talentApi.payroll.records(activePeriod.value.id, {
      page: recordsQuery.page,
      size: recordsQuery.size,
    })
    records.value = page.records
    recordTotal.value = page.total
  } catch (err) {
    recordsError.value = describeError(err)
  } finally {
    recordsLoading.value = false
  }
}

async function downloadRecordPdf(row: TalentPayrollRecord) {
  try {
    await talentApi.payroll.recordPdf(row.id)
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

// ---------- 发放单 ----------
const slips = ref<TalentPayslip[]>([])
const slipTotal = ref(0)
const slipLoading = ref(false)
const slipError = ref('')
const slipQuery = reactive({ page: 1, size: 10 })

async function loadSlips() {
  slipLoading.value = true
  slipError.value = ''
  try {
    const page = await talentApi.payroll.slips({ page: slipQuery.page, size: slipQuery.size })
    slips.value = page.records
    slipTotal.value = page.total
  } catch (err) {
    slipError.value = describeError(err)
  } finally {
    slipLoading.value = false
  }
}

async function reviewSlip(row: TalentPayslip, approved: boolean) {
  let opinion = ''
  try {
    const result = await ElMessageBox.prompt(
      approved ? '请输入通过意见（可选）' : '请输入驳回原因',
      approved ? '审批通过' : '审批驳回',
      { inputPlaceholder: '审批意见', confirmButtonText: '提交', cancelButtonText: '取消' },
    )
    opinion = result.value ?? ''
  } catch {
    return
  }
  try {
    await talentApi.payroll.approveSlip(row.id, { approved, opinion: opinion.trim() || undefined })
    ElMessage.success(approved ? '发放单已通过' : '发放单已驳回')
    await loadSlips()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

async function paySlip(row: TalentPayslip) {
  try {
    await ElMessageBox.confirm(`确认发放 ${row.slip_no}？`, '发放确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await talentApi.payroll.paySlip(row.id)
    ElMessage.success('已标记发放')
    await loadSlips()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

// ---------- 发放批次 ----------
const batches = ref<TalentPayBatch[]>([])
const batchTotal = ref(0)
const batchLoading = ref(false)
const batchError = ref('')
const batchQuery = reactive({ page: 1, size: 10 })
const batchDetailVisible = ref(false)
const batchDetail = ref<TalentPayBatch | null>(null)
const batchDetailLoading = ref(false)

const batchDialogVisible = ref(false)
const batchSaving = ref(false)
const batchFormError = ref('')
const batchForm = reactive({ slip_id: '', bank_code: '', remark: '' })

const receiptVisible = ref(false)
const receiptSaving = ref(false)
const receiptError = ref('')
const receiptForm = reactive({ batch_id: '', receipt_ref: '', receipt_date: '', failures: '' })

async function loadBatches() {
  batchLoading.value = true
  batchError.value = ''
  try {
    const page = await talentApi.payroll.batches({ page: batchQuery.page, size: batchQuery.size })
    batches.value = page.records
    batchTotal.value = page.total
  } catch (err) {
    batchError.value = describeError(err)
  } finally {
    batchLoading.value = false
  }
}

function openCreateBatch(row: TalentPayslip) {
  Object.assign(batchForm, { slip_id: String(row.id), bank_code: '', remark: '' })
  batchFormError.value = ''
  batchDialogVisible.value = true
}

async function submitBatch() {
  if (!batchForm.slip_id) return
  batchSaving.value = true
  batchFormError.value = ''
  try {
    await talentApi.payroll.createBatch({
      slip_id: batchForm.slip_id,
      bank_code: batchForm.bank_code.trim() || undefined,
      remark: batchForm.remark.trim() || undefined,
    })
    ElMessage.success('发放批次已创建')
    batchDialogVisible.value = false
    batchQuery.page = 1
    await Promise.all([loadBatches(), loadSlips()])
    activeTab.value = 'batches'
  } catch (err) {
    batchFormError.value = describeError(err)
  } finally {
    batchSaving.value = false
  }
}

async function openBatchDetail(row: TalentPayBatch) {
  batchDetailVisible.value = true
  batchDetailLoading.value = true
  batchDetail.value = null
  try {
    batchDetail.value = await talentApi.payroll.batch(row.id)
  } catch (err) {
    ElMessage.error(describeError(err))
  } finally {
    batchDetailLoading.value = false
  }
}

async function exportBatch(row: TalentPayBatch) {
  try {
    await talentApi.payroll.exportBatch(row.id)
    ElMessage.success('银行代发文件已下载')
    await Promise.all([loadBatches(), loadSlips()])
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

async function createVoucher(row: TalentPayBatch) {
  try {
    await ElMessageBox.confirm(`确认为批次 ${row.batch_no} 生成凭证草稿？`, '生成凭证', { type: 'warning' })
  } catch {
    return
  }
  try {
    const result = await talentApi.payroll.createVoucherDraft(row.id)
    ElMessage.success(`凭证已生成：${result.voucher_no ?? result.voucher_id ?? '已存在'}`)
    await loadBatches()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

function openReceipt(row: TalentPayBatch) {
  Object.assign(receiptForm, {
    batch_id: String(row.id),
    receipt_ref: row.receipt_ref ?? '',
    receipt_date: row.receipt_date ?? '',
    failures: '',
  })
  receiptError.value = ''
  receiptVisible.value = true
}

function parseFailures(text: string) {
  return text
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
    .map((line) => {
      const [employeeId, ...reason] = line.split(/[,，\s]+/)
      return { employee_id: employeeId, reason: reason.join(' ') || undefined }
    })
}

async function submitReceipt() {
  if (!receiptForm.receipt_ref.trim()) {
    receiptError.value = '回单编号不能为空'
    return
  }
  receiptSaving.value = true
  receiptError.value = ''
  try {
    const result = await talentApi.payroll.registerReceipt(receiptForm.batch_id, {
      receipt_ref: receiptForm.receipt_ref.trim(),
      receipt_date: receiptForm.receipt_date || undefined,
      failures: receiptForm.failures.trim() ? parseFailures(receiptForm.failures) : undefined,
    })
    ElMessage.success(`回单已登记：成功 ${result.success_count}，失败 ${result.failed_count}`)
    receiptVisible.value = false
    await Promise.all([loadBatches(), loadSlips(), loadPeriods()])
  } catch (err) {
    receiptError.value = describeError(err)
  } finally {
    receiptSaving.value = false
  }
}

// ---------- 银行账户 ----------
const accounts = ref<TalentBankAccount[]>([])
const accountsLoading = ref(false)
const accountsError = ref('')
const accountQuery = reactive({ employeeId: '' })
const employees = ref<TalentEmployeeListItem[]>([])
const accountDialogVisible = ref(false)
const accountSaving = ref(false)
const accountFormError = ref('')
const accountForm = reactive({ employee_id: '', account_name: '', bank_name: '', account_no: '' })

async function loadAccounts() {
  accountsLoading.value = true
  accountsError.value = ''
  try {
    accounts.value = await talentApi.payroll.bankAccounts({
      employeeId: accountQuery.employeeId || undefined,
    })
  } catch (err) {
    accountsError.value = describeError(err)
  } finally {
    accountsLoading.value = false
  }
}

async function loadEmployees() {
  try {
    const page = await talentApi.employees.list({ page: 1, size: 200 })
    employees.value = page.records
  } catch {
    employees.value = []
  }
}

function openAccountDialog() {
  Object.assign(accountForm, { employee_id: '', account_name: '', bank_name: '', account_no: '' })
  accountFormError.value = ''
  accountDialogVisible.value = true
}

async function submitAccount() {
  if (!accountForm.employee_id || !accountForm.account_name.trim() || !accountForm.bank_name.trim()
    || !accountForm.account_no.trim()) {
    accountFormError.value = '员工、户名、开户行与账号均为必填项'
    return
  }
  accountSaving.value = true
  accountFormError.value = ''
  try {
    await talentApi.payroll.upsertBankAccount({
      employee_id: accountForm.employee_id,
      account_name: accountForm.account_name.trim(),
      bank_name: accountForm.bank_name.trim(),
      account_no: accountForm.account_no.trim(),
    })
    ElMessage.success('银行账户已保存')
    accountDialogVisible.value = false
    await loadAccounts()
  } catch (err) {
    accountFormError.value = describeError(err)
  } finally {
    accountSaving.value = false
  }
}

const recordSummary = computed(() => ({
  gross: records.value.reduce((sum, row) => sum + (row.gross_pay ?? 0), 0),
  net: records.value.reduce((sum, row) => sum + (row.net_pay ?? 0), 0),
  masked: records.value.some((row) => row.amount_masked),
}))

function refreshAll() {
  void loadItems()
  void loadPeriods()
  void loadSlips()
  void loadBatches()
  void loadAccounts()
}

onMounted(() => {
  refreshAll()
  void loadEmployees()
})
</script>

<template>
  <div>
    <PageHeader
      module="云才 Talent"
      title="薪酬管理"
      description="薪资项、薪资周期核算、发放单审批与发放、银行代发批次与凭证。金额按 talent:payroll:amount:view 权限脱敏。"
    >
      <template #actions>
        <el-button @click="refreshAll">刷新</el-button>
      </template>
    </PageHeader>

    <el-tabs v-model="activeTab" type="border-card">
      <!-- 薪资周期 -->
      <el-tab-pane label="薪资周期" name="periods">
        <div class="fl-toolbar" style="display: flex; gap: 8px; margin-bottom: 12px">
          <el-button v-perm="'talent:admin:payroll:manage'" type="primary" @click="openPeriodDialog">新建周期</el-button>
          <el-button :loading="periodLoading" @click="loadPeriods">刷新</el-button>
        </div>
        <el-alert v-if="periodError" type="error" :closable="false" show-icon :title="periodError" style="margin-bottom: 12px" />
        <el-table :data="periods" v-loading="periodLoading" border stripe>
          <el-table-column prop="period_code" label="周期编码" width="150" />
          <el-table-column prop="start_date" label="开始" width="120" />
          <el-table-column prop="end_date" label="结束" width="120" />
          <el-table-column prop="pay_date" label="发放日" width="120" />
          <el-table-column label="状态" width="110">
            <template #default="{ row }">{{ label(periodStatusLabels, row.period_status) }}</template>
          </el-table-column>
          <el-table-column prop="employee_count" label="人数" width="90" />
          <el-table-column label="应发合计" width="130">
            <template #default="{ row }">{{ money(row.gross_total, row.amount_masked) }}</template>
          </el-table-column>
          <el-table-column label="实发合计" width="130">
            <template #default="{ row }">{{ money(row.net_total, row.amount_masked) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="280" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openRecords(row)">明细</el-button>
              <el-button
                v-perm="'talent:admin:payroll:manage'"
                link
                type="primary"
                :disabled="!['DRAFT', 'CALCULATED'].includes(row.period_status)"
                @click="calculatePeriod(row)"
              >
                核算
              </el-button>
              <el-button
                v-perm="'talent:admin:payroll:manage'"
                link
                type="success"
                :disabled="row.period_status !== 'CALCULATED'"
                @click="generateSlip(row)"
              >
                生成发放单
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="periodQuery.page"
          v-model:page-size="periodQuery.size"
          :total="periodTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          style="margin-top: 12px; justify-content: flex-end"
          @change="loadPeriods"
        />
      </el-tab-pane>

      <!-- 薪资项 -->
      <el-tab-pane label="薪资项" name="items">
        <div class="fl-toolbar" style="display: flex; gap: 8px; margin-bottom: 12px">
          <el-button v-perm="'talent:admin:payroll:manage'" type="primary" @click="openItemDialog">新建薪资项</el-button>
          <el-button :loading="itemsLoading" @click="loadItems">刷新</el-button>
        </div>
        <el-alert v-if="itemsError" type="error" :closable="false" show-icon :title="itemsError" style="margin-bottom: 12px" />
        <el-table :data="items" v-loading="itemsLoading" border stripe>
          <el-table-column prop="item_code" label="编码" width="140" />
          <el-table-column prop="item_name" label="名称" min-width="160" />
          <el-table-column label="类型" width="100">
            <template #default="{ row }">{{ label(itemTypeLabels, row.item_type) }}</template>
          </el-table-column>
          <el-table-column label="计算" width="100">
            <template #default="{ row }">{{ label(calcTypeLabels, row.calc_type) }}</template>
          </el-table-column>
          <el-table-column label="金额/比例" width="130">
            <template #default="{ row }">{{ money(row.amount, row.amount_masked) }}</template>
          </el-table-column>
          <el-table-column label="计税" width="80">
            <template #default="{ row }">{{ row.taxable ? '是' : '否' }}</template>
          </el-table-column>
          <el-table-column prop="item_status" label="状态" width="100" />
        </el-table>
      </el-tab-pane>

      <!-- 发放单 -->
      <el-tab-pane label="发放单" name="slips">
        <div class="fl-toolbar" style="display: flex; gap: 8px; margin-bottom: 12px">
          <el-button :loading="slipLoading" @click="loadSlips">刷新</el-button>
        </div>
        <el-alert v-if="slipError" type="error" :closable="false" show-icon :title="slipError" style="margin-bottom: 12px" />
        <el-table :data="slips" v-loading="slipLoading" border stripe>
          <el-table-column prop="slip_no" label="发放单号" min-width="180" />
          <el-table-column prop="period_code" label="周期" width="140" />
          <el-table-column prop="employee_count" label="人数" width="90" />
          <el-table-column label="应发合计" width="130">
            <template #default="{ row }">{{ money(row.gross_total, row.amount_masked) }}</template>
          </el-table-column>
          <el-table-column label="实发合计" width="130">
            <template #default="{ row }">{{ money(row.net_total, row.amount_masked) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="110">
            <template #default="{ row }">{{ label(slipStatusLabels, row.slip_status) }}</template>
          </el-table-column>
          <el-table-column label="创建时间" width="180">
            <template #default="{ row }">{{ formatDateTime(row.created_at) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="300" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'talent:admin:payroll:approve'"
                link
                type="success"
                :disabled="row.slip_status !== 'APPROVING'"
                @click="reviewSlip(row, true)"
              >
                通过
              </el-button>
              <el-button
                v-perm="'talent:admin:payroll:approve'"
                link
                type="danger"
                :disabled="row.slip_status !== 'APPROVING'"
                @click="reviewSlip(row, false)"
              >
                驳回
              </el-button>
              <el-button
                v-perm="'talent:admin:payroll:approve'"
                link
                type="primary"
                :disabled="row.slip_status !== 'APPROVED'"
                @click="paySlip(row)"
              >
                发放
              </el-button>
              <el-button
                v-perm="'talent:admin:payroll:manage'"
                link
                type="warning"
                :disabled="row.slip_status !== 'APPROVED'"
                @click="openCreateBatch(row)"
              >
                生成批次
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="slipQuery.page"
          v-model:page-size="slipQuery.size"
          :total="slipTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          style="margin-top: 12px; justify-content: flex-end"
          @change="loadSlips"
        />
      </el-tab-pane>

      <!-- 发放批次 -->
      <el-tab-pane label="发放批次" name="batches">
        <div class="fl-toolbar" style="display: flex; gap: 8px; margin-bottom: 12px">
          <el-button :loading="batchLoading" @click="loadBatches">刷新</el-button>
        </div>
        <el-alert v-if="batchError" type="error" :closable="false" show-icon :title="batchError" style="margin-bottom: 12px" />
        <el-table :data="batches" v-loading="batchLoading" border stripe>
          <el-table-column prop="batch_no" label="批次号" min-width="180" />
          <el-table-column prop="period_code" label="周期" width="140" />
          <el-table-column prop="employee_count" label="人数" width="90" />
          <el-table-column label="实发合计" width="130">
            <template #default="{ row }">{{ money(row.net_total, row.amount_masked) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="120">
            <template #default="{ row }">{{ label(batchStatusLabels, row.batch_status) }}</template>
          </el-table-column>
          <el-table-column prop="receipt_ref" label="回单号" width="150" />
          <el-table-column label="凭证" width="140">
            <template #default="{ row }">{{ row.voucher_id ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="320" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openBatchDetail(row)">明细</el-button>
              <el-button
                v-perm="'talent:admin:payroll:manage'"
                link
                type="primary"
                :disabled="!['CREATED', 'EXPORTED'].includes(row.batch_status)"
                @click="exportBatch(row)"
              >
                导出银行文件
              </el-button>
              <el-button
                v-perm="'talent:admin:payroll:manage'"
                link
                type="warning"
                :disabled="!['EXPORTED', 'RECEIPT_PARTIAL'].includes(row.batch_status)"
                @click="openReceipt(row)"
              >
                登记回单
              </el-button>
              <el-button
                v-perm="'talent:admin:payroll:manage'"
                link
                type="success"
                :disabled="row.batch_status === 'RECEIPT_PARTIAL' || !!row.voucher_id"
                @click="createVoucher(row)"
              >
                凭证
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="batchQuery.page"
          v-model:page-size="batchQuery.size"
          :total="batchTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          style="margin-top: 12px; justify-content: flex-end"
          @change="loadBatches"
        />
      </el-tab-pane>

      <!-- 银行账户 -->
      <el-tab-pane label="银行账户" name="accounts">
        <div class="fl-toolbar" style="display: flex; gap: 8px; margin-bottom: 12px">
          <el-select v-model="accountQuery.employeeId" clearable filterable placeholder="按员工筛选" style="width: 240px">
            <el-option
              v-for="e in employees"
              :key="String(e.id)"
              :label="`${e.name}（${e.emp_no}）`"
              :value="e.id"
            />
          </el-select>
          <el-button :loading="accountsLoading" @click="loadAccounts">查询</el-button>
          <el-button v-perm="'talent:admin:payroll:manage'" type="primary" @click="openAccountDialog">新增/更新</el-button>
        </div>
        <el-alert v-if="accountsError" type="error" :closable="false" show-icon :title="accountsError" style="margin-bottom: 12px" />
        <el-table :data="accounts" v-loading="accountsLoading" border stripe>
          <el-table-column prop="employee_id" label="员工 ID" width="180" show-overflow-tooltip />
          <el-table-column prop="employee_name" label="员工" width="140" />
          <el-table-column prop="account_name" label="户名" width="150" />
          <el-table-column prop="bank_name" label="开户行" min-width="180" />
          <el-table-column prop="account_no_masked" label="账号" min-width="180" />
          <el-table-column prop="status" label="状态" width="110" />
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 新建薪资项 -->
    <el-dialog v-model="itemDialogVisible" title="新建薪资项" width="560px">
      <el-alert v-if="itemFormError" type="error" :closable="false" show-icon :title="itemFormError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="编码" required>
          <el-input v-model="itemForm.item_code" placeholder="如 BONUS" />
        </el-form-item>
        <el-form-item label="名称" required>
          <el-input v-model="itemForm.item_name" placeholder="如 绩效奖金" />
        </el-form-item>
        <el-form-item label="类型" required>
          <el-select v-model="itemForm.item_type" style="width: 100%">
            <el-option label="收入" value="EARNING" />
            <el-option label="扣款" value="DEDUCTION" />
          </el-select>
        </el-form-item>
        <el-form-item label="计算方式" required>
          <el-select v-model="itemForm.calc_type" style="width: 100%">
            <el-option label="固定额" value="FIXED" />
            <el-option label="比例（按基本工资）" value="PERCENT" />
          </el-select>
        </el-form-item>
        <el-form-item label="金额/比例" required>
          <el-input v-model="itemForm.amount" placeholder="固定额填金额，比例填 0~1 小数" />
        </el-form-item>
        <el-form-item label="计税">
          <el-switch v-model="itemForm.taxable" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input v-model.number="itemForm.sort_no" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="itemForm.remark" type="textarea" :rows="2" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="itemDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="itemSaving" @click="submitItem">创建</el-button>
      </template>
    </el-dialog>

    <!-- 新建薪资周期 -->
    <el-dialog v-model="periodDialogVisible" title="新建薪资周期" width="520px">
      <el-alert v-if="periodFormError" type="error" :closable="false" show-icon :title="periodFormError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="周期编码" required>
          <el-input v-model="periodForm.period_code" placeholder="如 PAY-2026-12" />
        </el-form-item>
        <el-form-item label="开始日期" required>
          <el-date-picker v-model="periodForm.start_date" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="结束日期" required>
          <el-date-picker v-model="periodForm.end_date" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="发放日期">
          <el-date-picker v-model="periodForm.pay_date" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="periodDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="periodSaving" @click="submitPeriod">创建</el-button>
      </template>
    </el-dialog>

    <!-- 周期明细 -->
    <el-dialog v-model="recordsVisible" :title="`薪资明细 · ${activePeriod?.period_code ?? ''}`" width="1100px">
      <el-alert v-if="recordsError" type="error" :closable="false" show-icon :title="recordsError" style="margin-bottom: 12px" />
      <el-alert
        v-if="recordSummary.masked"
        type="info"
        :closable="false"
        show-icon
        title="当前账号无 talent:payroll:amount:view，金额已脱敏。"
        style="margin-bottom: 12px"
      />
      <el-table :data="records" v-loading="recordsLoading" border stripe size="small">
        <el-table-column prop="employee_name" label="员工" width="130" />
        <el-table-column label="基本工资" width="120">
          <template #default="{ row }">{{ money(row.base_salary, row.amount_masked) }}</template>
        </el-table-column>
        <el-table-column label="应发" width="120">
          <template #default="{ row }">{{ money(row.gross_pay, row.amount_masked) }}</template>
        </el-table-column>
        <el-table-column label="扣款" width="120">
          <template #default="{ row }">{{ money(row.deduction_total, row.amount_masked) }}</template>
        </el-table-column>
        <el-table-column label="个税" width="120">
          <template #default="{ row }">{{ money(row.tax_amount, row.amount_masked) }}</template>
        </el-table-column>
        <el-table-column label="实发" width="120">
          <template #default="{ row }">{{ money(row.net_pay, row.amount_masked) }}</template>
        </el-table-column>
        <el-table-column prop="rec_status" label="状态" width="110" />
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="downloadRecordPdf(row)">PDF</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="recordsQuery.page"
        v-model:page-size="recordsQuery.size"
        :total="recordTotal"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        style="margin-top: 12px; justify-content: flex-end"
        @change="loadRecords"
      />
    </el-dialog>

    <!-- 生成发放批次 -->
    <el-dialog v-model="batchDialogVisible" title="生成发放批次" width="520px">
      <el-alert v-if="batchFormError" type="error" :closable="false" show-icon :title="batchFormError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="发放单">
          <el-text>{{ batchForm.slip_id }}</el-text>
        </el-form-item>
        <el-form-item label="银行编码">
          <el-input v-model="batchForm.bank_code" placeholder="可选，如 ICBC" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="batchForm.remark" type="textarea" :rows="2" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="batchDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="batchSaving" @click="submitBatch">创建</el-button>
      </template>
    </el-dialog>

    <!-- 批次明细 -->
    <el-dialog v-model="batchDetailVisible" :title="`批次明细 · ${batchDetail?.batch_no ?? ''}`" width="1100px">
      <el-descriptions v-if="batchDetail" :column="3" border size="small" style="margin-bottom: 12px">
        <el-descriptions-item label="状态">{{ label(batchStatusLabels, batchDetail.batch_status) }}</el-descriptions-item>
        <el-descriptions-item label="周期">{{ batchDetail.period_code }}</el-descriptions-item>
        <el-descriptions-item label="人数">{{ batchDetail.employee_count }}</el-descriptions-item>
        <el-descriptions-item label="实发合计">{{ money(batchDetail.net_total, batchDetail.amount_masked) }}</el-descriptions-item>
        <el-descriptions-item label="回单号">{{ batchDetail.receipt_ref ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="回单日期">{{ batchDetail.receipt_date ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="银行文件">{{ batchDetail.file_name ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="SHA-256" :span="2">{{ batchDetail.file_sha256 ?? '-' }}</el-descriptions-item>
      </el-descriptions>
      <el-table :data="batchDetail?.items ?? []" v-loading="batchDetailLoading" border stripe size="small">
        <el-table-column prop="employee_name" label="员工" width="130" />
        <el-table-column prop="bank_name" label="开户行" min-width="150" />
        <el-table-column prop="account_no_masked" label="账号" min-width="160" />
        <el-table-column label="应发" width="110">
          <template #default="{ row }">{{ money(row.gross_pay, batchDetail?.amount_masked) }}</template>
        </el-table-column>
        <el-table-column label="个税" width="110">
          <template #default="{ row }">{{ money(row.tax_amount, batchDetail?.amount_masked) }}</template>
        </el-table-column>
        <el-table-column label="实发" width="110">
          <template #default="{ row }">{{ money(row.net_pay, batchDetail?.amount_masked) }}</template>
        </el-table-column>
        <el-table-column prop="item_status" label="状态" width="100" />
        <el-table-column prop="failure_reason" label="失败原因" min-width="150" />
      </el-table>
    </el-dialog>

    <!-- 登记回单 -->
    <el-dialog v-model="receiptVisible" title="登记银行回单" width="560px">
      <el-alert v-if="receiptError" type="error" :closable="false" show-icon :title="receiptError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="回单编号" required>
          <el-input v-model="receiptForm.receipt_ref" placeholder="银行回单号" />
        </el-form-item>
        <el-form-item label="回单日期">
          <el-date-picker v-model="receiptForm.receipt_date" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="失败明细">
          <el-input
            v-model="receiptForm.failures"
            type="textarea"
            :rows="4"
            placeholder="每行：员工ID,失败原因（全部成功则留空）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="receiptVisible = false">取消</el-button>
        <el-button type="primary" :loading="receiptSaving" @click="submitReceipt">登记</el-button>
      </template>
    </el-dialog>

    <!-- 银行账户 -->
    <el-dialog v-model="accountDialogVisible" title="新增/更新银行账户" width="540px">
      <el-alert v-if="accountFormError" type="error" :closable="false" show-icon :title="accountFormError" style="margin-bottom: 12px" />
      <el-form label-width="90px">
        <el-form-item label="员工" required>
          <el-select v-model="accountForm.employee_id" filterable placeholder="选择员工" style="width: 100%">
            <el-option
              v-for="e in employees"
              :key="String(e.id)"
              :label="`${e.name}（${e.emp_no}）`"
              :value="e.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="户名" required>
          <el-input v-model="accountForm.account_name" />
        </el-form-item>
        <el-form-item label="开户行" required>
          <el-input v-model="accountForm.bank_name" />
        </el-form-item>
        <el-form-item label="账号" required>
          <el-input v-model="accountForm.account_no" placeholder="明文仅提交，不回显" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="accountDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="accountSaving" @click="submitAccount">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
