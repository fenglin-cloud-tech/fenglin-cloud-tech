<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { arCollectionLevelMeta, arCollectionStatusMeta, arCustomerLevelMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true }
})

const emit = defineEmits(['changed'])

const data = ref(null)
const loading = ref(true)
const error = ref('')

const kpis = computed(() => data.value?.kpis || {})
const alerts = computed(() => data.value?.creditAlerts || [])
const topCustomers = computed(() => data.value?.topCustomers || [])
const reminders = computed(() => data.value?.collectionReminders || [])
const aging = computed(() => data.value?.aging || [])
const trend = computed(() => data.value?.trend || [])
const maxTrend = computed(() => Math.max(1, ...trend.value.map(item => Math.max(item.issued, item.collected))))
const hasData = computed(() => Boolean(data.value))

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.arDashboard()
  } catch (e) {
    error.value = e.message || '应收看板加载失败'
  } finally {
    loading.value = false
  }
}

function creditTone(alert) {
  return alert.creditStatus === 'EXCEEDED' ? 'danger' : 'warn'
}

function barWidth(ratio) {
  return `${Math.min(100, Math.max(0, Number(ratio) || 0))}%`
}

onMounted(() => {
  load()
  emit('changed')
})
</script>

<template>
  <div class="fin-dashboard">
    <StatusState v-if="loading" state="loading" title="正在加载应收看板…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="应收看板加载失败"
      :description="error"
      @retry="load"
    />
    <StatusState
      v-else-if="!hasData"
      state="empty"
      title="暂无应收数据"
      description="当前租户还没有销售发票与收款记录，创建销售发票后即可查看看板。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>应收余额</span>
          <b class="fin-num">{{ money(kpis.totalOutstanding) }}</b>
          <em>{{ kpis.invoiceCount || 0 }} 张未结发票</em>
        </div>
        <div class="fin-kpi is-danger">
          <span>逾期应收</span>
          <b class="fin-num">{{ money(kpis.overdue) }}</b>
          <em>{{ kpis.overdueCount || 0 }} 张逾期发票</em>
        </div>
        <div class="fin-kpi">
          <span>30 天内到期</span>
          <b class="fin-num">{{ money(kpis.dueIn30) }}</b>
          <em>建议提前安排回款</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>本月已回款</span>
          <b class="fin-num">{{ money(kpis.collectedThisMonth) }}</b>
          <em>截至 {{ data.asOfDate }}</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>信用预警</span>
          <b class="fin-num">{{ kpis.creditAlerts || 0 }}</b>
          <em>待跟进催收 {{ kpis.collectionOpen || 0 }} 笔</em>
        </div>
      </section>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>账龄结构</h3>
              <p class="fin-muted">按发票到期日归集未结金额，逾期越久风险越高。</p>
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
                <span class="fin-bar-fill" :class="`tone-${item.key === 'CURRENT' ? 'ok' : item.key === 'D1_30' ? 'info' : item.key === 'D90_PLUS' ? 'danger' : 'warn'}`" :style="{ width: barWidth(item.ratio) }"></span>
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
              <h3>信用额度预警</h3>
              <p class="fin-muted">占用达到 80% 提醒，超过 100% 需信用审批后开票。</p>
            </div>
            <span class="fin-badge tone-warn">{{ alerts.length }} 家</span>
          </div>
          <StatusState v-if="!alerts.length" state="empty" title="暂无信用预警" description="所有客户信用额度占用正常。" />
          <ul v-else class="fin-alert-list">
            <li v-for="alert in alerts" :key="alert.customerId">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ alert.customerName }}</span>
                <StatusBadge
                  :label="alert.creditStatus === 'EXCEEDED' ? '已超额' : '接近额度'"
                  :tone="creditTone(alert)"
                />
              </div>
              <div class="fin-bar-track">
                <span class="fin-bar-fill" :class="`tone-${creditTone(alert)}`" :style="{ width: barWidth(alert.creditRatio) }"></span>
              </div>
              <div class="fin-aging-meta fin-muted">
                <span>已用 {{ money(alert.usedCredit) }} / {{ money(alert.creditLimit) }}</span>
                <span>{{ alert.creditRatio }}%</span>
              </div>
              <p v-if="alert.overdueAmount" class="fin-alert-note">
                其中逾期 {{ money(alert.overdueAmount) }}，建议暂停新增赊销。
              </p>
            </li>
          </ul>
        </section>
      </div>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>应收 TOP 客户</h3>
              <p class="fin-muted">按未结应收余额排序，优先跟进高占用客户。</p>
            </div>
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>客户</th>
                  <th>等级</th>
                  <th class="right">应收余额</th>
                  <th class="right">其中逾期</th>
                  <th class="right">额度占用</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in topCustomers" :key="item.customerId">
                  <td>{{ item.customerName }}</td>
                  <td>
                    <StatusBadge :label="arCustomerLevelMeta(item.level).label" :tone="arCustomerLevelMeta(item.level).tone" outline />
                  </td>
                  <td class="right fin-num">{{ money(item.outstanding) }}</td>
                  <td class="right fin-num" :class="{ 'fin-danger-text': item.overdueAmount > 0 }">{{ money(item.overdueAmount) }}</td>
                  <td class="right fin-num">{{ item.creditRatio }}%</td>
                </tr>
              </tbody>
            </table>
          </div>
          <StatusState v-if="!topCustomers.length" state="empty" title="暂无客户应收" />
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>催收提醒</h3>
              <p class="fin-muted">按逾期天数排序，可在「催收提醒」页登记跟进记录。</p>
            </div>
          </div>
          <StatusState v-if="!reminders.length" state="empty" title="暂无催收提醒" description="当前没有逾期发票。" />
          <ul v-else class="fin-reminder-list">
            <li v-for="item in reminders" :key="item.id">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ item.customerName }}</span>
                <StatusBadge :label="arCollectionLevelMeta(item.level).label" :tone="arCollectionLevelMeta(item.level).tone" />
              </div>
              <p class="fin-muted">
                {{ item.invoiceNo }} · 逾期 {{ item.overdueDays }} 天 · 未收 {{ money(item.outstanding) }}
              </p>
              <div class="fin-reminder-foot">
                <StatusBadge :label="arCollectionStatusMeta(item.status).label" :tone="arCollectionStatusMeta(item.status).tone" outline />
                <span class="fin-muted">{{ item.promiseDate ? `承诺 ${item.promiseDate} 回款` : `最近联系 ${item.lastContact || '—'}` }}</span>
              </div>
            </li>
          </ul>
        </section>
      </div>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>近三月开票与回款</h3>
            <p class="fin-muted">演示数据按自然月汇总，用于观察收入确认与回款节奏。</p>
          </div>
        </div>
        <div class="fin-trend">
          <div v-for="item in trend" :key="item.month" class="fin-trend-item">
            <div class="fin-trend-bars">
              <span class="fin-trend-bar issued" :style="{ height: `${Math.round((item.issued / maxTrend) * 100)}%` }"></span>
              <span class="fin-trend-bar collected" :style="{ height: `${Math.round((item.collected / maxTrend) * 100)}%` }"></span>
            </div>
            <b>{{ item.month }}</b>
            <span class="fin-muted">开票 {{ money(item.issued) }}</span>
            <span class="fin-muted">回款 {{ money(item.collected) }}</span>
          </div>
        </div>
      </section>
    </template>
  </div>
</template>
