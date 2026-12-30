<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { apPrepaymentStatusMeta, apSupplierCategoryLabel, apSupplierStatusMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref(null)
const loading = ref(true)
const error = ref('')

const kpis = computed(() => data.value?.kpis || {})
const aging = computed(() => data.value?.aging || [])
const topSuppliers = computed(() => data.value?.topSuppliers || [])
const upcoming = computed(() => data.value?.upcomingPayments || [])
const prepayments = computed(() => data.value?.prepayments || [])
const trend = computed(() => data.value?.trend || [])
const maxTrend = computed(() => Math.max(1, ...trend.value.map(item => Math.max(item.invoiced, item.paid))))
const hasData = computed(() => Boolean(data.value))

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.apDashboard()
  } catch (e) {
    error.value = e.message || '应付看板加载失败'
  } finally {
    loading.value = false
  }
}

function barWidth(ratio) {
  return `${Math.min(100, Math.max(0, Number(ratio) || 0))}%`
}

function bucketTone(key) {
  if (key === 'CURRENT') return 'ok'
  if (key === 'D1_30') return 'info'
  if (key === 'D90_PLUS') return 'danger'
  return 'warn'
}

onMounted(load)
</script>

<template>
  <div class="fin-dashboard">
    <StatusState v-if="loading" state="loading" title="正在加载应付看板…" />
    <StatusState v-else-if="error" state="error" title="应付看板加载失败" :description="error" @retry="load" />
    <StatusState
      v-else-if="!hasData"
      state="empty"
      title="暂无应付数据"
      description="当前租户还没有采购发票与付款记录，录入采购发票后即可查看看板。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>应付余额</span>
          <b class="fin-num">{{ money(kpis.totalPayable) }}</b>
          <em>{{ kpis.invoiceCount || 0 }} 张未结发票</em>
        </div>
        <div class="fin-kpi is-danger">
          <span>逾期应付</span>
          <b class="fin-num">{{ money(kpis.overdue) }}</b>
          <em>{{ kpis.overdueCount || 0 }} 张逾期发票</em>
        </div>
        <div class="fin-kpi">
          <span>30 天内到期</span>
          <b class="fin-num">{{ money(kpis.dueIn30) }}</b>
          <em>建议提前安排资金</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>本月已付款</span>
          <b class="fin-num">{{ money(kpis.paidThisMonth) }}</b>
          <em>待核销付款单 {{ kpis.pendingPayments || 0 }} 张</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>预付款余额</span>
          <b class="fin-num">{{ money(kpis.prepaymentBalance) }}</b>
          <em>可核销至采购发票</em>
        </div>
      </section>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>账龄结构</h3>
              <p class="fin-muted">按采购发票到期日归集未付金额，逾期越久资金压力越大。</p>
            </div>
            <span class="fin-muted">合计 {{ money(aging.reduce((sum, item) => sum + item.amount, 0)) }}</span>
          </div>
          <ul class="fin-aging-list">
            <li v-for="item in aging" :key="item.key">
              <div class="fin-aging-head">
                <span>{{ item.label }}</span>
                <b class="fin-num">{{ money(item.amount) }}</b>
              </div>
              <div class="fin-bar-track">
                <span class="fin-bar-fill" :class="`tone-${bucketTone(item.key)}`" :style="{ width: barWidth(item.ratio) }"></span>
              </div>
              <div class="fin-aging-meta fin-muted">
                <span>{{ item.count }} 张</span>
                <span>{{ item.ratio }}%</span>
              </div>
            </li>
          </ul>
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>近期到期付款</h3>
              <p class="fin-muted">按到期日排序，便于出纳安排资金计划。</p>
            </div>
          </div>
          <StatusState v-if="!upcoming.length" state="empty" title="暂无近期到期付款" />
          <ul v-else class="fin-reminder-list">
            <li v-for="item in upcoming" :key="item.invoiceId">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ item.supplierName }}</span>
                <StatusBadge :label="item.daysLeft <= 7 ? '7 天内到期' : `${item.daysLeft} 天后到期`" :tone="item.daysLeft <= 7 ? 'warn' : 'info'" />
              </div>
              <p class="fin-muted">{{ item.invoiceNo }} · 到期 {{ item.dueDate }}</p>
              <div class="fin-reminder-foot">
                <span class="fin-num fin-strong">{{ money(item.outstanding) }}</span>
                <span class="fin-muted">未付金额</span>
              </div>
            </li>
          </ul>
        </section>
      </div>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>应付 TOP 供应商</h3>
              <p class="fin-muted">按未付余额排序，关注高占比供应商的付款安排。</p>
            </div>
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>供应商</th>
                  <th>类别</th>
                  <th class="right">应付余额</th>
                  <th class="right">其中逾期</th>
                  <th class="right">预付余额</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in topSuppliers" :key="item.supplierId">
                  <td>{{ item.supplierName }}</td>
                  <td>{{ apSupplierCategoryLabel(item.category) }}</td>
                  <td class="right fin-num">{{ money(item.outstanding) }}</td>
                  <td class="right fin-num" :class="{ 'fin-danger-text': item.overdueAmount > 0 }">{{ money(item.overdueAmount) }}</td>
                  <td class="right fin-num">{{ money(item.prepaidBalance) }}</td>
                  <td><StatusBadge :label="apSupplierStatusMeta(item.status).label" :tone="apSupplierStatusMeta(item.status).tone" outline /></td>
                </tr>
              </tbody>
            </table>
          </div>
          <StatusState v-if="!topSuppliers.length" state="empty" title="暂无供应商应付" />
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>预付款余额</h3>
              <p class="fin-muted">可在「预付款」页核销到对应采购发票。</p>
            </div>
          </div>
          <StatusState v-if="!prepayments.length" state="empty" title="暂无预付款余额" />
          <ul v-else class="fin-reminder-list">
            <li v-for="item in prepayments" :key="item.id">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ item.supplierName }}</span>
                <StatusBadge :label="apPrepaymentStatusMeta(item.status).label" :tone="apPrepaymentStatusMeta(item.status).tone" />
              </div>
              <p class="fin-muted">{{ item.no }} · {{ item.purpose || item.memo }}</p>
              <div class="fin-reminder-foot">
                <span class="fin-num fin-strong">{{ money(item.remaining) }}</span>
                <span class="fin-muted">可核销余额</span>
              </div>
            </li>
          </ul>
        </section>
      </div>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>近三月采购与付款</h3>
            <p class="fin-muted">演示数据按自然月汇总，用于观察采购入账与付款节奏。</p>
          </div>
        </div>
        <div class="fin-trend">
          <div v-for="item in trend" :key="item.month" class="fin-trend-item">
            <div class="fin-trend-bars">
              <span class="fin-trend-bar issued" :style="{ height: `${Math.round((item.invoiced / maxTrend) * 100)}%` }"></span>
              <span class="fin-trend-bar collected" :style="{ height: `${Math.round((item.paid / maxTrend) * 100)}%` }"></span>
            </div>
            <b>{{ item.month }}</b>
            <span class="fin-muted">采购 {{ money(item.invoiced) }}</span>
            <span class="fin-muted">付款 {{ money(item.paid) }}</span>
          </div>
        </div>
      </section>
    </template>
  </div>
</template>
