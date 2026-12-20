<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { rateText } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref(null)
const loading = ref(true)
const error = ref('')

const kpis = computed(() => data.value?.kpis || {})
const stats = computed(() => data.value?.invoiceStats || {})
const alerts = computed(() => data.value?.alerts || [])
const calendar = computed(() => data.value?.filingCalendar || [])
const ledger = computed(() => data.value?.recentLedger || [])
const vat = computed(() => data.value?.vat || {})
const surtax = computed(() => data.value?.surtax || {})
const cit = computed(() => data.value?.cit || {})

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.taxDashboard()
  } catch (e) {
    error.value = e.message || '税务看板加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="fin-dashboard">
    <StatusState v-if="loading" state="loading" title="正在加载税务看板…" />
    <StatusState v-else-if="error" state="error" title="税务看板加载失败" :description="error" @retry="load" />
    <StatusState
      v-else-if="!data"
      state="empty"
      title="暂无税务数据"
      description="当前租户还没有涉税发票与申报记录。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>销项税额</span>
          <b class="fin-num">{{ money(kpis.outputTax) }}</b>
          <em>{{ data.period }} · {{ stats.outputCount || 0 }} 张销项发票</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>进项税额</span>
          <b class="fin-num">{{ money(kpis.inputTax) }}</b>
          <em>{{ stats.inputCount || 0 }} 张进项发票</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>应纳增值税</span>
          <b class="fin-num">{{ money(kpis.vatPayable) }}</b>
          <em>含转出 {{ money(vat.inputTransferOut) }} · 上期留抵 {{ money(vat.previousCredit) }}</em>
        </div>
        <div class="fin-kpi">
          <span>附加税费</span>
          <b class="fin-num">{{ money(kpis.surtaxTotal) }}</b>
          <em>以应纳增值税为计征依据</em>
        </div>
        <div class="fin-kpi" :class="kpis.pendingPaymentAmount ? 'is-danger' : 'is-ok'">
          <span>待缴税款</span>
          <b class="fin-num">{{ money(kpis.pendingPaymentAmount) }}</b>
          <em>{{ kpis.pendingPaymentCount || 0 }} 笔待缴 · 企税应补 {{ money(kpis.citDue) }}</em>
        </div>
      </section>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>发票池概览</h3>
              <p class="fin-muted">销项与进项发票按状态归集，查验后计入当期申报。</p>
            </div>
            <span class="fin-badge tone-info">{{ stats.total || 0 }} 张</span>
          </div>
          <div class="fin-summary-grid">
            <div class="fin-summary-item">
              <span>销项含税金额</span>
              <b class="fin-num">{{ money(stats.outputAmount) }}</b>
            </div>
            <div class="fin-summary-item">
              <span>进项含税金额</span>
              <b class="fin-num">{{ money(stats.inputAmount) }}</b>
            </div>
            <div class="fin-summary-item is-ok">
              <span>已查验 / 已入账</span>
              <b class="fin-num">{{ (stats.verified || 0) + (stats.registered || 0) }}</b>
            </div>
            <div class="fin-summary-item" :class="stats.pending ? 'is-danger' : ''">
              <span>待查验 / 异常</span>
              <b class="fin-num">{{ (stats.pending || 0) + (stats.abnormal || 0) }}</b>
            </div>
          </div>
          <div class="fin-kv fin-detail-kv">
            <div>
              <dt>增值税税负率</dt>
              <dd>{{ rateText(kpis.taxBurdenRate) }}</dd>
            </div>
            <div>
              <dt>企业所得税预缴</dt>
              <dd>{{ money(cit.prepaid) }} / 应缴 {{ money(cit.taxPayable) }}</dd>
            </div>
            <div>
              <dt>附加税费合计</dt>
              <dd>{{ money(surtax.total) }}</dd>
            </div>
          </div>
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>税务风险提示</h3>
              <p class="fin-muted">逾期申报、异常发票与待查验事项会在此集中提醒。</p>
            </div>
            <span class="fin-badge" :class="alerts.length ? 'tone-danger' : 'tone-ok'">{{ alerts.length }} 条</span>
          </div>
          <StatusState
            v-if="!alerts.length"
            state="empty"
            title="暂无税务风险提示"
            description="当期发票查验与申报缴纳状态正常。"
          />
          <ul v-else class="fin-alert-list">
            <li v-for="alert in alerts" :key="alert.id">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ alert.title }}</span>
                <StatusBadge :label="alert.tone === 'danger' ? '高风险' : '需关注'" :tone="alert.tone" />
              </div>
              <p class="fin-alert-note">{{ alert.detail }}</p>
            </li>
          </ul>
        </section>
      </div>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>申报日历</h3>
              <p class="fin-muted">按税种列出下一申报期限与当前状态。</p>
            </div>
            <span class="fin-muted">{{ data.period }}</span>
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>申报事项</th>
                  <th>所属期</th>
                  <th>申报期限</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in calendar" :key="item.key">
                  <td>{{ item.title }}</td>
                  <td>{{ item.period }}</td>
                  <td>{{ item.dueDate }}</td>
                  <td>
                    <StatusBadge
                      :label="item.status"
                      :tone="item.status.includes('逾期') ? 'danger' : (item.status.includes('完成') ? 'ok' : 'warn')"
                    />
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>最近税务台账</h3>
              <p class="fin-muted">计税、抵扣与缴税凭证的最近记录。</p>
            </div>
            <span class="fin-muted">借方 / 贷方</span>
          </div>
          <ul class="fin-record-list">
            <li v-for="item in ledger" :key="item.id">
              <div>
                <span class="fin-cell-main">{{ item.summary }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.date }} · {{ item.voucherNo }}</span>
              </div>
              <b class="fin-num">{{ item.debit ? `借 ${money(item.debit)}` : `贷 ${money(item.credit)}` }}</b>
            </li>
          </ul>
        </section>
      </div>
    </template>
  </div>
</template>
