<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { treasuryAccountStatusMeta, treasuryAccountTypeMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const emit = defineEmits(['go'])

const data = ref(null)
const loading = ref(true)
const error = ref('')

const kpis = computed(() => data.value?.kpis || {})
const accounts = computed(() => data.value?.accounts || [])
const forecast = computed(() => data.value?.forecast || [])
const alerts = computed(() => data.value?.alerts || [])
const positions = computed(() => data.value?.positions || [])
const maxFlow = computed(() => Math.max(1, ...forecast.value.map(item => Math.max(item.inflow, item.outflow))))

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.treasuryDashboard()
  } catch (e) {
    error.value = e.message || '资金看板加载失败'
  } finally {
    loading.value = false
  }
}

function barHeight(value) {
  return `${Math.max(4, (Number(value) || 0) / maxFlow.value * 96)}px`
}

function alertTone(level) {
  if (level === 'danger') return 'danger'
  if (level === 'warn') return 'warn'
  return 'info'
}

onMounted(load)
</script>

<template>
  <div class="fin-dashboard">
    <StatusState v-if="loading" state="loading" title="正在加载资金看板…" />
    <StatusState v-else-if="error" state="error" title="资金看板加载失败" :description="error" @retry="load" />
    <StatusState
      v-else-if="!data"
      state="empty"
      title="暂无资金数据"
      description="当前租户还没有银行账户与资金流水。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi is-ok">
          <span>资金总余额</span>
          <b class="fin-num">{{ money(kpis.totalBalance) }}</b>
          <em>{{ kpis.accountCount || 0 }} 个账户 · 折合人民币</em>
        </div>
        <div class="fin-kpi">
          <span>可用余额</span>
          <b class="fin-num">{{ money(kpis.available) }}</b>
          <em>冻结 {{ money(kpis.frozen) }}</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>今日流入 / 流出</span>
          <b class="fin-num">{{ money(kpis.todayInflow) }}</b>
          <em>流出 {{ money(kpis.todayOutflow) }}</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>待执行指令</span>
          <b class="fin-num">{{ kpis.pendingInstructions || 0 }}</b>
          <em>执行失败 {{ kpis.failedInstructions || 0 }} 笔</em>
        </div>
        <div class="fin-kpi">
          <span>在库票据</span>
          <b class="fin-num">{{ money(kpis.billBalance) }}</b>
          <em>银行承兑 / 商业承兑 / 信用证</em>
        </div>
      </section>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>未来 7 日资金头寸</h3>
              <p class="fin-muted">按收付款计划预测每日流入流出，提前识别头寸缺口。</p>
            </div>
            <span class="fin-muted">单位：元</span>
          </div>
          <div class="fin-trend">
            <div v-for="item in forecast" :key="item.date" class="fin-trend-item">
              <div class="fin-trend-bars">
                <span class="fin-trend-bar collected" :style="{ height: barHeight(item.inflow) }" :title="`流入 ${money(item.inflow)}`"></span>
                <span class="fin-trend-bar issued" :style="{ height: barHeight(item.outflow) }" :title="`流出 ${money(item.outflow)}`"></span>
              </div>
              <span class="fin-muted">{{ item.date.slice(5) }}</span>
            </div>
          </div>
          <div class="fin-trend-legend fin-muted">
            <span><i class="fin-legend-dot actual"></i>预计流入</span>
            <span><i class="fin-legend-dot budget"></i>预计流出</span>
          </div>
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>资金预警</h3>
              <p class="fin-muted">账户冻结、大额待执行、计划待审批与票据到期集中提示。</p>
            </div>
            <span class="fin-badge" :class="alerts.length ? 'tone-danger' : 'tone-ok'">{{ alerts.length }} 条</span>
          </div>
          <StatusState v-if="!alerts.length" state="empty" title="暂无资金预警" description="账户、指令与票据状态均正常。" />
          <ul v-else class="fin-alert-list">
            <li v-for="alert in alerts" :key="alert.id">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ alert.title }}</span>
                <StatusBadge
                  :label="alert.level === 'danger' ? '紧急' : (alert.level === 'warn' ? '关注' : '提示')"
                  :tone="alertTone(alert.level)"
                />
              </div>
              <p class="fin-alert-note">{{ alert.detail }}</p>
              <button v-if="alert.action" class="fin-link" type="button" @click="emit('go', alert.action)">前往处理 →</button>
            </li>
          </ul>
        </section>
      </div>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>主要银行账户</h3>
              <p class="fin-muted">按余额排序的重点监控账户，完整清单见「银行账户」。</p>
            </div>
            <button class="fin-btn small" type="button" @click="emit('go', 'accounts')">全部账户</button>
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>银行 / 账户</th>
                  <th>类型</th>
                  <th class="right">余额</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in accounts" :key="item.id">
                  <td>
                    <span class="fin-cell-main">{{ item.bank }} {{ item.accountNo }}</span>
                    <span class="fin-cell-sub fin-muted">{{ item.entity }} · {{ item.branch }}</span>
                  </td>
                  <td>{{ treasuryAccountTypeMeta(item.type).label }}</td>
                  <td class="right fin-num">{{ item.currency }} {{ money(item.balance) }}</td>
                  <td>
                    <StatusBadge
                      :label="treasuryAccountStatusMeta(item.status).label"
                      :tone="treasuryAccountStatusMeta(item.status).tone"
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
              <h3>币种头寸</h3>
              <p class="fin-muted">按币种折算人民币，含汇率与冻结金额。</p>
            </div>
            <button class="fin-btn small" type="button" @click="emit('go', 'positions')">头寸明细</button>
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>币种</th>
                  <th class="right">余额</th>
                  <th class="right">汇率</th>
                  <th class="right">折合人民币</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in positions" :key="item.id">
                  <td><span class="fin-strong">{{ item.currency }}</span></td>
                  <td class="right fin-num">{{ money(item.amount) }}</td>
                  <td class="right fin-num">{{ item.rate }}</td>
                  <td class="right fin-num">{{ money(item.cnyAmount) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </template>
  </div>
</template>
