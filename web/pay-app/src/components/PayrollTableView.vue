<script setup>
import { computed, reactive } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { PAYROLL_STATUS_MAP } from '../constants'
import { amount, currency, maskAccount, monthLabel } from '../format'

const props = defineProps({
  rows: { type: Array, default: () => [] },
  run: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  departments: { type: Array, default: () => [] },
  filters: { type: Object, default: () => ({ department: 'ALL', keyword: '' }) },
  period: { type: String, default: '' }
})

const emit = defineEmits(['search', 'retry'])

const draft = reactive({
  department: props.filters.department || 'ALL',
  keyword: props.filters.keyword || ''
})

const totals = computed(() => props.rows.reduce((acc, row) => ({
  headcount: acc.headcount + 1,
  gross: acc.gross + Number(row.gross || 0),
  social: acc.social + Number(row.socialPersonal || 0) + Number(row.fundPersonal || 0),
  tax: acc.tax + Number(row.tax || 0),
  other: acc.other + Number(row.otherDeduction || 0),
  net: acc.net + Number(row.net || 0)
}), { headcount: 0, gross: 0, social: 0, tax: 0, other: 0, net: 0 }))

const statusMeta = computed(() => PAYROLL_STATUS_MAP[props.run?.status] || PAYROLL_STATUS_MAP.DRAFT)

const departmentStats = computed(() =>
  props.departments.map(dept => ({
    id: dept.id,
    name: dept.name,
    headcount: props.rows.filter(row => row.departmentId === dept.id).length,
    gross: props.rows
      .filter(row => row.departmentId === dept.id)
      .reduce((sum, row) => sum + Number(row.gross || 0), 0)
  }))
)

function submit() {
  emit('search', { department: draft.department, keyword: draft.keyword })
}

function selectDepartment(value) {
  draft.department = value
  submit()
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载工资表…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="工资表加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else>
    <section class="pay-table-summary">
      <article class="pay-summary-cell">
        <span>计薪人数</span>
        <strong class="pay-num">{{ totals.headcount }} 人</strong>
      </article>
      <article class="pay-summary-cell">
        <span>应发合计</span>
        <strong class="pay-num">{{ currency(totals.gross) }}</strong>
      </article>
      <article class="pay-summary-cell">
        <span>社保公积金</span>
        <strong class="pay-num">{{ currency(totals.social) }}</strong>
      </article>
      <article class="pay-summary-cell">
        <span>个人所得税</span>
        <strong class="pay-num">{{ currency(totals.tax) }}</strong>
      </article>
      <article class="pay-summary-cell is-accent">
        <span>实发合计</span>
        <strong class="pay-num">{{ currency(totals.net) }}</strong>
      </article>
    </section>

    <section class="pay-toolbar">
      <div class="pay-toolbar-stack">
        <div class="pay-dept-chips">
          <button
            class="pay-chip"
            :class="{ active: draft.department === 'ALL' }"
            type="button"
            @click="selectDepartment('ALL')"
          >
            全部部门
            <span>{{ rows.length }}</span>
          </button>
          <button
            v-for="dept in departmentStats"
            :key="dept.id"
            class="pay-chip"
            :class="{ active: draft.department === dept.id }"
            type="button"
            @click="selectDepartment(dept.id)"
          >
            {{ dept.name }}
            <span>{{ dept.headcount }}</span>
          </button>
        </div>
        <div class="pay-filters">
          <label class="pay-field">
            <span class="pay-field-label">部门</span>
            <select v-model="draft.department" class="pay-select" @change="submit">
              <option value="ALL">全部部门</option>
              <option v-for="dept in departments" :key="dept.id" :value="dept.id">{{ dept.name }}</option>
            </select>
          </label>
          <label class="pay-field">
            <span class="pay-field-label">员工</span>
            <input
              v-model="draft.keyword"
              class="pay-input"
              type="search"
              placeholder="姓名 / 工号"
              @keyup.enter="submit"
            />
          </label>
          <button class="pay-btn primary" type="button" @click="submit">查询</button>
          <button class="pay-btn" type="button" @click="selectDepartment('ALL')">重置</button>
        </div>
      </div>
      <div class="pay-toolbar-right">
        <StatusBadge :label="statusMeta.label" :tone="statusMeta.tone" />
        <span class="pay-muted">{{ monthLabel(period) }} · 共 {{ rows.length }} 人</span>
      </div>
    </section>

    <StatusState
      v-if="!rows.length"
      state="empty"
      title="本期工资表尚无数据"
      description="请先在算薪向导中完成数据校验与试算，再回到工资表查看逐人明细。"
    />

    <template v-else>
      <div class="pay-table-wrap">
        <table class="pay-table">
          <thead>
            <tr>
              <th>部门</th>
              <th>员工</th>
              <th class="pay-cell-amount">应发</th>
              <th class="pay-cell-amount">社保公积金</th>
              <th class="pay-cell-amount">个人所得税</th>
              <th class="pay-cell-amount">其他扣款</th>
              <th class="pay-cell-amount">实发</th>
              <th>银行卡</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.id">
              <td>{{ row.department }}</td>
              <td>
                <div class="pay-cell-main">
                  <strong>{{ row.name }}</strong>
                  <span class="pay-cell-sub pay-num">{{ row.employeeNo }} · {{ row.position }}</span>
                </div>
              </td>
              <td class="pay-cell-amount pay-num">{{ amount(row.gross) }}</td>
              <td class="pay-cell-amount pay-num pay-muted">
                {{ amount(row.socialPersonal + row.fundPersonal) }}
              </td>
              <td class="pay-cell-amount pay-num">{{ amount(row.tax) }}</td>
              <td class="pay-cell-amount pay-num" :class="{ 'pay-danger-text': row.otherDeduction > 0 }">
                {{ amount(row.otherDeduction) }}
              </td>
              <td class="pay-cell-amount pay-num pay-amount-strong">{{ amount(row.net) }}</td>
              <td>
                <div class="pay-cell-main">
                  <span>{{ row.bankName }}</span>
                  <span class="pay-cell-sub pay-num">{{ maskAccount(row.bankAccount) }}</span>
                </div>
              </td>
            </tr>
          </tbody>
          <tfoot>
            <tr class="pay-total-row">
              <td colspan="2">合计 · {{ totals.headcount }} 人</td>
              <td class="pay-cell-amount pay-num">{{ amount(totals.gross) }}</td>
              <td class="pay-cell-amount pay-num">{{ amount(totals.social) }}</td>
              <td class="pay-cell-amount pay-num">{{ amount(totals.tax) }}</td>
              <td class="pay-cell-amount pay-num">{{ amount(totals.other) }}</td>
              <td class="pay-cell-amount pay-num">{{ amount(totals.net) }}</td>
              <td></td>
            </tr>
          </tfoot>
        </table>
      </div>
      <p class="pay-table-foot">
        工资表按当前筛选口径汇总，实发 = 应发 − 社保公积金 − 个人所得税 − 其他扣款；
        锁定后工资表数据不可修改并作为银行代发与个税申报依据。
      </p>
    </template>
  </template>
</template>
