<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import { amount, currency, monthLabel } from '../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  summary: { type: Object, default: null },
  months: { type: Array, default: () => [] },
  selectedEmployee: { type: Object, default: null },
  period: { type: String, default: '' },
  periods: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['period-change', 'select-employee', 'retry'])

const summaryValue = computed(() => props.summary || { headcount: 0, cumulativeIncome: 0, taxable: 0, cumulativeTax: 0, currentTax: 0 })

const brackets = [
  { range: '不超过 36,000', rate: '3%', deduction: '0' },
  { range: '36,000 – 144,000', rate: '10%', deduction: '2,520' },
  { range: '144,000 – 300,000', rate: '20%', deduction: '16,920' },
  { range: '300,000 – 420,000', rate: '25%', deduction: '31,920' },
  { range: '420,000 – 660,000', rate: '30%', deduction: '52,920' },
  { range: '660,000 – 960,000', rate: '35%', deduction: '85,920' },
  { range: '超过 960,000', rate: '45%', deduction: '181,920' }
]
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载个税明细…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="个税明细加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else>
    <section class="pay-toolbar">
      <div class="pay-filters">
        <label class="pay-field">
          <span class="pay-field-label">税款期间</span>
          <select
            class="pay-select"
            :value="period"
            aria-label="选择税款期间"
            @change="emit('period-change', $event.target.value)"
          >
            <option v-for="item in periods" :key="item.period" :value="item.period">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="pay-toolbar-right">
        <span class="pay-muted">累计预扣法 · 专项附加扣除按月累计</span>
      </div>
    </section>

    <section class="pay-tax-summary">
      <article class="pay-summary-cell">
        <span>累计收入</span>
        <strong class="pay-num">{{ currency(summaryValue.cumulativeIncome) }}</strong>
      </article>
      <article class="pay-summary-cell">
        <span>累计应纳税所得额</span>
        <strong class="pay-num">{{ currency(summaryValue.taxable) }}</strong>
      </article>
      <article class="pay-summary-cell">
        <span>累计应纳个税</span>
        <strong class="pay-num">{{ currency(summaryValue.cumulativeTax) }}</strong>
      </article>
      <article class="pay-summary-cell is-accent">
        <span>本期应补（退）</span>
        <strong class="pay-num">{{ currency(summaryValue.currentTax) }}</strong>
      </article>
    </section>

    <StatusState
      v-if="!items.length"
      state="empty"
      title="本期暂无可计算的个税数据"
      description="完成薪酬试算后，个税明细会按累计预扣法自动生成。"
    />

    <template v-else>
      <section class="pay-card">
        <header class="pay-card-head">
          <h2>员工个税明细</h2>
          <span class="pay-head-note">{{ monthLabel(period) }} · {{ items.length }} 人 · 点击行查看月度明细</span>
        </header>
        <div class="pay-table-wrap" style="border: 0;">
          <table class="pay-table">
            <thead>
              <tr>
                <th>员工</th>
                <th>部门</th>
                <th class="pay-cell-amount">累计收入</th>
                <th class="pay-cell-amount">累计减除费用</th>
                <th class="pay-cell-amount">专项附加扣除</th>
                <th class="pay-cell-amount">应纳税所得额</th>
                <th>税率</th>
                <th class="pay-cell-amount">累计应纳</th>
                <th class="pay-cell-amount">已预缴</th>
                <th class="pay-cell-amount">本期应补（退）</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="item in items"
                :key="item.employeeId"
                class="is-clickable"
                :class="{ 'is-selected': selectedEmployee && selectedEmployee.id === item.employeeId }"
                @click="emit('select-employee', item.employeeId)"
              >
                <td>
                  <div class="pay-cell-main">
                    <strong>{{ item.name }}</strong>
                    <span class="pay-cell-sub pay-num">{{ item.employeeNo }}</span>
                  </div>
                </td>
                <td>{{ item.department }}</td>
                <td class="pay-cell-amount pay-num">{{ amount(item.cumulativeIncome) }}</td>
                <td class="pay-cell-amount pay-num">{{ amount(item.cumulativeDeduction) }}</td>
                <td class="pay-cell-amount pay-num">{{ amount(item.cumulativeSpecial) }}</td>
                <td class="pay-cell-amount pay-num">{{ amount(item.taxable) }}</td>
                <td><span class="pay-rate">{{ item.rateLabel || '—' }}</span></td>
                <td class="pay-cell-amount pay-num">{{ amount(item.cumulativeTax) }}</td>
                <td class="pay-cell-amount pay-num pay-muted">{{ amount(item.paidTax) }}</td>
                <td class="pay-cell-amount pay-num pay-amount-strong">{{ amount(item.currentTax) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <div class="pay-tax-layout">
        <section class="pay-card">
          <header class="pay-card-head">
            <h2>{{ selectedEmployee ? `${selectedEmployee.name} · 月度预扣明细` : '月度预扣明细' }}</h2>
            <span class="pay-head-note">近 6 个月</span>
          </header>
          <div class="pay-table-wrap" style="border: 0;">
            <table class="pay-table">
              <thead>
                <tr>
                  <th>月份</th>
                  <th class="pay-cell-amount">累计收入</th>
                  <th class="pay-cell-amount">累计应纳税所得额</th>
                  <th>适用税率</th>
                  <th class="pay-cell-amount">累计应纳</th>
                  <th class="pay-cell-amount">本月预扣</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in months" :key="item.month">
                  <td>{{ item.label }}</td>
                  <td class="pay-cell-amount pay-num">{{ amount(item.income) }}</td>
                  <td class="pay-cell-amount pay-num">{{ amount(item.taxable) }}</td>
                  <td><span class="pay-rate">{{ item.rateLabel }}</span></td>
                  <td class="pay-cell-amount pay-num">{{ amount(item.cumulativeTax) }}</td>
                  <td class="pay-cell-amount pay-num">{{ amount(item.currentTax) }}</td>
                </tr>
                <tr v-if="!months.length">
                  <td colspan="6" class="pay-muted" style="text-align: center; padding: 20px;">
                    选择上方员工查看月度累计预扣明细。
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <section class="pay-card">
          <header class="pay-card-head">
            <h2>综合所得税率表</h2>
            <span class="pay-head-note">年度累计 · 速算扣除数</span>
          </header>
          <div class="pay-card-body">
            <table class="pay-mini-table">
              <thead>
                <tr>
                  <th>应纳税所得额</th>
                  <th>税率</th>
                  <th class="pay-cell-amount">速算扣除数</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in brackets" :key="item.range">
                  <td>{{ item.range }}</td>
                  <td>{{ item.rate }}</td>
                  <td class="pay-cell-amount pay-num">{{ item.deduction }}</td>
                </tr>
              </tbody>
            </table>
            <p class="pay-muted" style="font-size: 11px; margin-top: 10px;">
              本期应补（退）= 累计应纳个税 − 已预缴税额。专项附加扣除包括子女教育、继续教育、
              住房贷款利息、住房租金、赡养老人、3 岁以下婴幼儿照护等。
            </p>
          </div>
        </section>
      </div>
    </template>
  </template>
</template>
