<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu } from '../../composables'
import { dateText, money } from '../../format'
import { EDU_PERMISSIONS, REDUCTION_TYPES, optionLabel } from '../../constants'
import { reductionActionState } from '../../permissions'

const edu = useEdu()
const canWrite = computed(() => edu.can(EDU_PERMISSIONS.FIN_WRITE))

const filters = reactive({ studentNo: '', status: '' })
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '',
  students: [], bills: []
})
const createDialog = reactive({ open: false, busy: false, error: '' })
const form = reactive({})
const approveDialog = reactive({ open: false, busy: false, error: '', item: null })
const approveForm = reactive({ decision: 'APPROVED', comment: '' })

const columns = [
  { key: 'reductionNo', label: '减免单号', width: '136px' },
  { key: 'studentName', label: '学生' },
  { key: 'reductionType', label: '类型', width: '86px' },
  { key: 'amount', label: '减免金额', width: '108px', align: 'right', mono: true },
  { key: 'deferToDate', label: '缓缴至', width: '96px' },
  { key: 'reason', label: '原因' },
  { key: 'status', label: '状态', width: '96px' },
  { key: 'actions', label: '操作', width: '90px' }
]

const stats = computed(() => ({
  total: state.total,
  applied: state.items.filter(item => ['APPLIED', 'APPROVED'].includes(item.status))
    .reduce((sum, item) => sum + (item.amount || 0), 0),
  pending: state.items.filter(item => item.status === 'PENDING_APPROVAL').length,
  deferred: state.items.filter(item => item.status === 'DEFERRED').length
}))
const studentMap = computed(() => Object.fromEntries(state.students.map(item => [item.studentId, item])))
const billOptions = computed(() => state.bills.filter(bill =>
  bill.studentId === form.studentId && bill.status !== 'CANCELLED'
))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.reductions({
      studentNo: filters.studentNo,
      status: filters.status,
      term: edu.filters.term,
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ reductions: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

async function loadAux() {
  try {
    const [students, bills] = await Promise.all([
      edu.api.students({ size: 100 }),
      edu.api.bills({ term: edu.filters.term, size: 100 })
    ])
    state.students = students.items
    state.bills = bills.items
    edu.absorb({ students: students.items, bills: bills.items })
  } catch {
    state.students = []
    state.bills = []
  }
}

function resetForm() {
  const student = state.students[0]
  Object.assign(form, {
    studentId: student?.studentId || '',
    billId: '',
    term: edu.filters.term,
    reductionType: 'GRANT',
    amount: 500,
    ratio: 0,
    deferToDate: '',
    reason: ''
  })
}

function openCreate() {
  resetForm()
  createDialog.error = ''
  createDialog.open = true
}

function changeStudent() {
  form.billId = ''
  const student = studentMap.value[form.studentId]
  if (student) {
    const bill = state.bills.find(item => item.studentId === student.studentId && item.arrearsAmount > 0)
    form.billId = bill?.billId || ''
  }
}

async function submitCreate() {
  const required = ['studentId', 'term', 'reductionType']
  const missing = required.filter(key => !form[key])
  if (missing.length) {
    createDialog.error = `请填写：${missing.join('、')}`
    return
  }
  if (form.reductionType === 'DEFER' && !form.deferToDate) {
    createDialog.error = '缓缴必须填写缓缴截止日期'
    return
  }
  if (form.reductionType !== 'DEFER' && !form.amount) {
    createDialog.error = '减免金额必须大于 0'
    return
  }
  createDialog.busy = true
  createDialog.error = ''
  try {
    const created = await edu.api.createReduction({
      ...form,
      amount: Number(form.amount),
      ratio: Number(form.ratio)
    })
    edu.notify(`减免单 ${created.reductionNo} 已提交审批`)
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
    await edu.api.approveReduction(approveDialog.item.reductionId, approveForm)
    edu.notify(approveForm.decision === 'APPROVED' ? '减免已审批并落账' : '减免已驳回')
    approveDialog.open = false
    await load()
    await loadAux()
  } catch (error) {
    approveDialog.error = edu.describeError(error)
  } finally {
    approveDialog.busy = false
  }
}

function changePage(page) {
  state.page = page
  load()
}

onMounted(async () => {
  await loadAux()
  await load()
})
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="减免单" :value="stats.total" hint="当前学期" />
      <StatTile label="已落账金额" :value="money(stats.applied, 2)" hint="本页已通过" tone="brass" />
      <StatTile label="待审批" :value="stats.pending" hint="审批后触发账单重算" />
      <StatTile label="缓缴" :value="stats.deferred" hint="不减少应收，仅延期" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>学号</label>
        <input v-model="filters.studentNo" class="edu-input" placeholder="前缀匹配" @keyup.enter="state.page = 1; load()" />
      </div>
      <div class="edu-field">
        <label>状态</label>
        <select v-model="filters.status" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部状态</option>
          <option value="PENDING_APPROVAL">待审批</option>
          <option value="APPROVED">已通过</option>
          <option value="APPLIED">已落账</option>
          <option value="DEFERRED">缓缴</option>
          <option value="REJECTED">已驳回</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">查询</button>
      <button v-if="canWrite" class="edu-btn is-primary" type="button" @click="openCreate">登记减免</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>减免与奖助</h2><p>审批通过后按账单重算应收；缓缴不减少应收，仅调整到期日</p></div>
        <span class="edu-tag">{{ state.total }} 条</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="reductionId"
          :loading="state.loading"
          empty-text="当前学期没有减免记录"
          empty-hint="登记奖助学金、学费减免或缓缴。"
        >
          <template #cell-reductionNo="{ row }"><span class="edu-num">{{ row.reductionNo }}</span></template>
          <template #cell-studentName="{ row }">
            <div><strong>{{ studentMap[row.studentId]?.name || row.studentNo }}</strong></div>
            <div class="edu-hint">{{ row.studentNo }}</div>
          </template>
          <template #cell-reductionType="{ row }">{{ optionLabel(REDUCTION_TYPES, row.reductionType) }}</template>
          <template #cell-amount="{ row }">{{ row.reductionType === 'DEFER' ? '—' : money(row.amount, 2) }}</template>
          <template #cell-deferToDate="{ row }">{{ dateText(row.deferToDate) }}</template>
          <template #cell-reason="{ row }">
            <span class="edu-hint">{{ row.reason || '—' }}</span>
          </template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-actions="{ row }">
            <button
              v-if="reductionActionState(row, edu.can).approve.allowed"
              class="edu-btn is-text is-small"
              type="button"
              @click="openApprove(row)"
            >审批</button>
            <span v-else class="edu-hint">—</span>
          </template>
        </DataTable>
        <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
      </div>
    </section>

    <ModalDialog
      :open="createDialog.open"
      title="登记减免 / 缓缴"
      subtitle="减免金额不得超过账单未缴余额；审批通过后落账。"
      width="660px"
      :busy="createDialog.busy"
      confirm-text="提交审批"
      @close="createDialog.open = false"
      @confirm="submitCreate"
    >
      <div v-if="createDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ createDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>学生 <span class="edu-required">*</span></label>
          <select v-model="form.studentId" class="edu-select" @change="changeStudent">
            <option v-for="item in state.students" :key="item.studentId" :value="item.studentId">
              {{ item.name }} · {{ item.studentNo }}
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>关联账单</label>
          <select v-model="form.billId" class="edu-select">
            <option value="">不指定（仅登记）</option>
            <option v-for="bill in billOptions" :key="bill.billId" :value="bill.billId">
              {{ bill.billNo }} · 欠 {{ money(bill.arrearsAmount, 2) }}
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>减免类型</label>
          <select v-model="form.reductionType" class="edu-select">
            <option v-for="item in REDUCTION_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>学期</label>
          <select v-model="form.term" class="edu-select">
            <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div v-if="form.reductionType !== 'DEFER'" class="edu-field">
          <label>减免金额</label>
          <input v-model.number="form.amount" class="edu-input" type="number" min="0" step="0.01" />
        </div>
        <div v-if="form.reductionType === 'DEFER'" class="edu-field">
          <label>缓缴至</label>
          <input v-model="form.deferToDate" class="edu-input" type="date" />
        </div>
        <div class="edu-field is-span-2">
          <label>原因 / 依据</label>
          <textarea v-model="form.reason" class="edu-textarea" maxlength="300"></textarea>
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="approveDialog.open"
      title="审批减免"
      :subtitle="approveDialog.item?.reductionNo || ''"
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
            <option value="APPROVED">通过并落账</option>
            <option value="REJECTED">驳回</option>
          </select>
        </div>
        <div class="edu-field is-span-2">
          <label>审批意见</label>
          <textarea v-model="approveForm.comment" class="edu-textarea" maxlength="200"></textarea>
        </div>
      </div>
      <div class="edu-note" style="margin-top: 10px;">通过后按账单累计减免并重算应收，已缴金额不受影响。</div>
    </ModalDialog>
  </div>
</template>
