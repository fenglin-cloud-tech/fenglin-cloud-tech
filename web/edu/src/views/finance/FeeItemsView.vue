<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu } from '../../composables'
import { dateText, money, todayText } from '../../format'
import {
  EDU_PERMISSIONS,
  FEE_TYPES,
  INVOICE_TYPES,
  LEVELS,
  REFUND_CALC_MODES,
  optionLabel
} from '../../constants'

const edu = useEdu()
const canWrite = computed(() => edu.can(EDU_PERMISSIONS.FIN_WRITE))

const filters = reactive({ term: edu.filters.term, feeType: '', majorCode: '', status: '' })
const state = reactive({ items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '' })
const dialog = reactive({ open: false, busy: false, error: '', mode: 'create' })
const form = reactive({})

const columns = [
  { key: 'itemCode', label: '项目编码', width: '112px' },
  { key: 'name', label: '收费项目' },
  { key: 'feeType', label: '费用类型', width: '84px' },
  { key: 'scope', label: '适用范围', width: '118px' },
  { key: 'amount', label: '标准金额', width: '108px', align: 'right', mono: true },
  { key: 'invoiceType', label: '票据', width: '104px' },
  { key: 'refundRuleCode', label: '退费规则', width: '100px' },
  { key: 'effective', label: '有效期', width: '150px' },
  { key: 'status', label: '状态', width: '76px' },
  { key: 'actions', label: '操作', width: '100px' }
]

const stats = computed(() => ({
  total: state.total,
  active: state.items.filter(item => item.status === 'ACTIVE').length,
  tuition: state.items.filter(item => item.feeType === 'TUITION').length,
  amount: state.items.reduce((sum, item) => sum + (item.amount || 0), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.feeItems({
      term: filters.term,
      feeType: filters.feeType,
      majorCode: filters.majorCode,
      status: filters.status,
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ feeItems: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function resetForm() {
  Object.assign(form, {
    itemCode: '',
    name: '',
    feeType: 'TUITION',
    schoolYear: String(edu.filters.term).slice(0, 9),
    term: filters.term,
    level: 'HIGHER_VOCATIONAL',
    majorCode: '',
    amount: 6000,
    currency: 'CNY',
    invoiceType: 'FINANCIAL_RECEIPT',
    reductionAllowed: true,
    refundRuleCode: 'BY_TERM_RATIO',
    // 生效日期默认今日（可改）：后端以此作为收费标准的生效锚点，缺省会被拒绝
    effectiveFrom: todayText(),
    effectiveTo: '',
    status: 'ACTIVE',
    version: 1
  })
}

function openCreate() {
  resetForm()
  dialog.mode = 'create'
  dialog.error = ''
  dialog.open = true
}

function openEdit(row) {
  Object.assign(form, {
    itemId: row.itemId,
    ...row,
    version: row.version
  })
  dialog.mode = 'edit'
  dialog.error = ''
  dialog.open = true
}

const REQUIRED_LABELS = {
  itemCode: '收费项目编码',
  name: '收费项目名称',
  feeType: '费用类型',
  level: '培养层次',
  amount: '标准金额',
  invoiceType: '票据类型',
  effectiveFrom: '生效日期'
}

async function submit() {
  const required = ['itemCode', 'name', 'feeType', 'level', 'amount', 'invoiceType', 'effectiveFrom']
  const missing = required
    .filter(key => form[key] === '' || form[key] === null || form[key] === undefined)
    .map(key => REQUIRED_LABELS[key] || key)
  if (missing.length) {
    dialog.error = `请填写：${missing.join('、')}`
    return
  }
  dialog.busy = true
  dialog.error = ''
  try {
    const body = {
      ...form,
      amount: Number(form.amount),
      status: form.status || 'ACTIVE'
    }
    delete body.itemId
    if (dialog.mode === 'create') {
      delete body.version
      const created = await edu.api.createFeeItem(body)
      edu.notify(`收费项目 ${created.itemCode} 已创建`)
    } else {
      await edu.api.updateFeeItem(form.itemId, body)
      edu.notify('收费项目已更新，新版本对后续出账生效')
    }
    dialog.open = false
    await load()
  } catch (error) {
    dialog.error = edu.describeError(error)
  } finally {
    dialog.busy = false
  }
}

async function toggle(row) {
  try {
    await edu.api.updateFeeItem(row.itemId, {
      status: row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE',
      version: row.version
    })
    edu.notify(row.status === 'ACTIVE' ? '收费项目已停用' : '收费项目已启用')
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
      <StatTile label="收费项目" :value="stats.total" hint="当前学期" />
      <StatTile label="启用中" :value="stats.active" hint="可参与出账" />
      <StatTile label="学费标准" :value="stats.tuition" hint="按专业分别维护" tone="brass" />
      <StatTile label="当前页标准合计" :value="money(stats.amount, 2)" hint="仅参考，不用于出账" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>学期</label>
        <select v-model="filters.term" class="edu-select" @change="state.page = 1; load()">
          <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>费用类型</label>
        <select v-model="filters.feeType" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部类型</option>
          <option v-for="item in FEE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>专业</label>
        <select v-model="filters.majorCode" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部专业</option>
          <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>状态</label>
        <select v-model="filters.status" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部状态</option>
          <option value="ACTIVE">启用</option>
          <option value="DISABLED">停用</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">查询</button>
      <button v-if="canWrite" class="edu-btn is-primary" type="button" @click="openCreate">新建收费项目</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>收费标准</h2><p>按学期、层次与专业维护；已出账账单不因标准修改而回溯</p></div>
        <span class="edu-tag">{{ state.total }} 项</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="itemId"
          :loading="state.loading"
          empty-text="当前学期没有收费项目"
          empty-hint="先配置学费、住宿费等标准，再进行学期出账。"
        >
          <template #cell-itemCode="{ row }"><span class="edu-num">{{ row.itemCode }}</span></template>
          <template #cell-name="{ row }"><strong>{{ row.name }}</strong></template>
          <template #cell-feeType="{ row }">{{ optionLabel(FEE_TYPES, row.feeType) }}</template>
          <template #cell-scope="{ row }">
            {{ optionLabel(LEVELS, row.level) }}
            <div class="edu-hint">{{ row.majorCode ? edu.meta.majors.find(item => item.value === row.majorCode)?.label : '全部专业' }}</div>
          </template>
          <template #cell-amount="{ row }">{{ money(row.amount, 2) }}</template>
          <template #cell-invoiceType="{ row }">{{ optionLabel(INVOICE_TYPES, row.invoiceType) }}</template>
          <template #cell-refundRuleCode="{ row }">{{ optionLabel(REFUND_CALC_MODES, row.refundRuleCode) }}</template>
          <template #cell-effective="{ row }">
            <div class="edu-hint">{{ dateText(row.effectiveFrom) }} → {{ dateText(row.effectiveTo) }}</div>
          </template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-actions="{ row }">
            <div class="edu-actions">
              <button v-if="canWrite" class="edu-btn is-text is-small" type="button" @click="openEdit(row)">编辑</button>
              <button v-if="canWrite" class="edu-btn is-text is-small" type="button" @click="toggle(row)">
                {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
              </button>
            </div>
          </template>
        </DataTable>
        <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
      </div>
    </section>

    <ModalDialog
      :open="dialog.open"
      :title="dialog.mode === 'create' ? '新建收费项目' : '编辑收费项目'"
      subtitle="金额为含税标准；收费项目编码在租户内唯一。"
      width="720px"
      :busy="dialog.busy"
      confirm-text="保存"
      @close="dialog.open = false"
      @confirm="submit"
    >
      <div v-if="dialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ dialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>项目编码 <span class="edu-required">*</span></label>
          <input v-model="form.itemCode" class="edu-input" maxlength="32" />
        </div>
        <div class="edu-field">
          <label>项目名称 <span class="edu-required">*</span></label>
          <input v-model="form.name" class="edu-input" maxlength="128" />
        </div>
        <div class="edu-field">
          <label>费用类型</label>
          <select v-model="form.feeType" class="edu-select">
            <option v-for="item in FEE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>学期</label>
          <select v-model="form.term" class="edu-select">
            <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>层次</label>
          <select v-model="form.level" class="edu-select">
            <option v-for="item in LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>适用专业</label>
          <select v-model="form.majorCode" class="edu-select">
            <option value="">全部专业</option>
            <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>标准金额 <span class="edu-required">*</span></label>
          <input v-model.number="form.amount" class="edu-input" type="number" min="0" step="0.01" />
        </div>
        <div class="edu-field">
          <label>票据类型</label>
          <select v-model="form.invoiceType" class="edu-select">
            <option v-for="item in INVOICE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>退费规则</label>
          <select v-model="form.refundRuleCode" class="edu-select">
            <option v-for="item in REFUND_CALC_MODES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>允许减免</label>
          <label class="edu-check">
            <input v-model="form.reductionAllowed" type="checkbox" />
            允许减免 / 奖助
          </label>
        </div>
        <div class="edu-field">
          <label>生效日期 <span class="edu-required">*</span></label>
          <input v-model="form.effectiveFrom" class="edu-input" type="date" />
        </div>
        <div class="edu-field">
          <label>失效日期</label>
          <input v-model="form.effectiveTo" class="edu-input" type="date" />
        </div>
      </div>
    </ModalDialog>
  </div>
</template>
