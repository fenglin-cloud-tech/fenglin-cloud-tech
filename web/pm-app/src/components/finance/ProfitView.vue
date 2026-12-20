<script setup>
import { computed } from 'vue'
import StatusState from '../StatusState.vue'
import { compactCurrency, currency, percent } from '../../format'

const props = defineProps({
  project: { type: Object, default: null },
  finance: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['retry'])

const costRows = computed(() => (props.finance?.costByType || []).map(item => ({
  ...item,
  ratio: item.ratio || 0
})))
const costTotal = computed(() => Number(props.finance?.totalCost || 0))
const revenue = computed(() => Number(props.finance?.recognizedRevenue || 0))
const grossProfit = computed(() => Number(props.finance?.grossProfit ?? (revenue.value - costTotal.value)))
const grossMargin = computed(() => Number(props.finance?.grossMargin ?? (revenue.value > 0 ? grossProfit.value / revenue.value : 0)))
const budgetAmount = computed(() => Number(props.finance?.budgetAmount || 0))
const budgetConsumed = computed(() => Number(props.finance?.budgetConsumed || 0))
const budgetRemaining = computed(() => budgetAmount.value - costTotal.value)
const contractAmount = computed(() => Number(props.finance?.contractAmount || 0))
const unrecognized = computed(() => Math.max(0, contractAmount.value - revenue.value))
const marginTone = computed(() => (grossMargin.value >= 0.2 ? 'is-good' : grossMargin.value >= 0 ? 'is-watch' : 'is-risk'))
</script>

<template>
  <section>
    <StatusState v-if="loading" state="loading" title="正在加载项目损益…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="项目损益加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <template v-else-if="finance">
      <div class="pm-stat-grid cols-4">
        <div class="pm-stat">
          <span class="pm-stat-label">已确认收入</span>
          <strong class="pm-stat-value is-currency">{{ compactCurrency(revenue) }}</strong>
          <div class="pm-stat-foot"><span>合同 {{ compactCurrency(contractAmount) }}</span><span class="pm-muted">确认率 {{ percent(finance.recognitionRate, 1) }}</span></div>
        </div>
        <div class="pm-stat">
          <span class="pm-stat-label">成本合计</span>
          <strong class="pm-stat-value is-currency">{{ compactCurrency(costTotal) }}</strong>
          <div class="pm-stat-foot"><span>人工 / 费用 / 采购</span><span class="pm-muted">待确认 {{ compactCurrency(finance.pendingCost) }}</span></div>
        </div>
        <div class="pm-stat">
          <span class="pm-stat-label">项目毛利</span>
          <strong class="pm-stat-value is-currency" :class="{ 'pm-danger-text': grossProfit < 0 }">{{ compactCurrency(grossProfit) }}</strong>
          <div class="pm-stat-foot"><span>收入 − 成本</span><span :class="grossMargin >= 0 ? 'pm-ok-text' : 'pm-danger-text'">毛利率 {{ percent(grossMargin, 1) }}</span></div>
        </div>
        <div class="pm-stat is-accent">
          <span class="pm-stat-label">预算执行</span>
          <strong class="pm-stat-value">{{ percent(budgetConsumed, 1) }}</strong>
          <div class="pm-stat-foot"><span>预算 {{ compactCurrency(budgetAmount) }}</span><span class="pm-muted">结余 {{ compactCurrency(budgetRemaining) }}</span></div>
        </div>
      </div>

      <div class="pm-detail-grid">
        <div class="pm-card">
          <div class="pm-card-head"><h4>项目损益表</h4><span class="pm-muted">{{ project?.name }}</span></div>
          <table class="pm-table pm-pl-table">
            <tbody>
              <tr class="is-section"><td>营业收入</td><td class="is-right">{{ currency(revenue) }}</td></tr>
              <tr><td>合同金额</td><td class="is-right">{{ currency(contractAmount) }}</td></tr>
              <tr><td>其中：已确认收入</td><td class="is-right">{{ currency(revenue) }}</td></tr>
              <tr><td>　　　未确认收入</td><td class="is-right">{{ currency(unrecognized) }}</td></tr>
              <tr class="is-section"><td>营业成本</td><td class="is-right">{{ currency(costTotal) }}</td></tr>
              <tr v-for="row in costRows" :key="row.type">
                <td>{{ row.label }}</td>
                <td class="is-right">{{ currency(row.amount) }}</td>
              </tr>
              <tr><td>待确认成本（备忘）</td><td class="is-right pm-muted">{{ currency(finance.pendingCost) }}</td></tr>
              <tr class="is-total"><td>项目毛利</td><td class="is-right">{{ currency(grossProfit) }}</td></tr>
              <tr class="is-total"><td>毛利率</td><td class="is-right">{{ percent(grossMargin, 1) }}</td></tr>
            </tbody>
          </table>
        </div>

        <div>
          <div class="pm-card">
            <div class="pm-card-head"><h4>成本结构</h4><span class="pm-muted">占比</span></div>
            <div v-for="row in costRows" :key="row.type" class="pm-budget-row">
              <span>{{ row.label }}</span>
              <div class="pm-progress"><span :style="`width: ${percent(row.ratio)}`"></span></div>
              <span class="pm-num">{{ percent(row.ratio, 1) }}</span>
            </div>
          </div>

          <div class="pm-card">
            <div class="pm-card-head"><h4>毛利健康度</h4><span class="pm-muted">项目经营口径</span></div>
            <div class="pm-margin" :class="marginTone">
              <strong>{{ percent(grossMargin, 1) }}</strong>
              <span>{{ grossMargin >= 0.2 ? '毛利健康' : grossMargin >= 0 ? '毛利偏低，需关注成本' : '毛利为负，需启动经营改善' }}</span>
            </div>
            <p class="pm-muted" style="font-size: 11.5px;">
              预算使用 {{ percent(budgetConsumed, 1) }}，开票 {{ compactCurrency(finance.billing?.invoiced) }}，
              回款 {{ compactCurrency(finance.billing?.received) }}，逾期 {{ finance.billing?.overdueCount || 0 }} 笔。
            </p>
          </div>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head"><h4>月度成本趋势</h4><span class="pm-muted">最近 {{ finance.monthly?.length || 0 }} 个月</span></div>
        <div class="pm-table-wrap">
          <table class="pm-table">
            <thead>
              <tr>
                <th>期间</th>
                <th class="is-right">人工成本</th>
                <th class="is-right">费用成本</th>
                <th class="is-right">采购成本</th>
                <th class="is-right">合计</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in finance.monthly" :key="row.period">
                <td><span class="pm-cell-no">{{ row.period }}</span></td>
                <td class="is-right"><span class="pm-num">{{ currency(row.labor) }}</span></td>
                <td class="is-right"><span class="pm-num">{{ currency(row.expense) }}</span></td>
                <td class="is-right"><span class="pm-num">{{ currency(row.procurement) }}</span></td>
                <td class="is-right"><span class="pm-num">{{ currency(row.total) }}</span></td>
              </tr>
              <tr v-if="!finance.monthly?.length">
                <td colspan="5" class="is-center pm-muted">暂无月度成本数据</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>
  </section>
</template>
