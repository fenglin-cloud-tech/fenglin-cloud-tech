<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { money, signedMoney } from '../format'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref(null)
const loading = ref(true)
const error = ref('')

const positions = computed(() => data.value?.items || [])
const entities = computed(() => data.value?.entities || [])
const forecast = computed(() => data.value?.forecast || [])
const summary = computed(() => data.value?.summary || {})

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.treasuryPositions()
  } catch (e) {
    error.value = e.message || '头寸数据加载失败'
  } finally {
    loading.value = false
  }
}

function net(item) {
  return (Number(item.inflow) || 0) - (Number(item.outflow) || 0)
}

onMounted(load)
</script>

<template>
  <div class="fin-party-list">
    <StatusState v-if="loading" state="loading" title="正在加载头寸与余额…" />
    <StatusState v-else-if="error" state="error" title="头寸数据加载失败" :description="error" @retry="load" />
    <StatusState v-else-if="!data" state="empty" title="暂无头寸数据" description="当前租户还没有资金账户与头寸记录。" />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi is-ok">
          <span>折合人民币头寸</span>
          <b class="fin-num">{{ money(summary.cnyAmount) }}</b>
          <em>截至 {{ data.asOfDate }}</em>
        </div>
        <div class="fin-kpi">
          <span>可用头寸</span>
          <b class="fin-num">{{ money(summary.available) }}</b>
          <em>可随时支付</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>冻结金额</span>
          <b class="fin-num">{{ money(summary.frozen) }}</b>
          <em>保证金 / 司法冻结</em>
        </div>
        <div class="fin-kpi">
          <span>币种数量</span>
          <b class="fin-num">{{ positions.length }}</b>
          <em>含 CNY / USD / EUR / HKD</em>
        </div>
      </section>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>币种头寸与余额</h3>
              <p class="fin-muted">按币种列示账面余额、可用、冻结与折算人民币金额。</p>
            </div>
            <span class="fin-badge tone-info">{{ data.asOfDate }}</span>
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>币种</th>
                  <th class="right">账面余额</th>
                  <th class="right">可用</th>
                  <th class="right">冻结</th>
                  <th class="right">汇率</th>
                  <th class="right">折合人民币</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in positions" :key="item.id">
                  <td><span class="fin-strong">{{ item.currency }}</span></td>
                  <td class="right fin-num">{{ money(item.amount) }}</td>
                  <td class="right fin-num">{{ money(item.available) }}</td>
                  <td class="right fin-num" :class="{ 'fin-danger-text': item.frozen > 0 }">{{ money(item.frozen) }}</td>
                  <td class="right fin-num">{{ item.rate }}</td>
                  <td class="right fin-num">{{ money(item.cnyAmount) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>法人主体余额分布</h3>
              <p class="fin-muted">按法人主体展示资金占比，便于集团内资金调配。</p>
            </div>
            <span class="fin-muted">{{ entities.length }} 个主体</span>
          </div>
          <ul class="fin-alert-list">
            <li v-for="item in entities" :key="item.id">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ item.entity }}</span>
                <span class="fin-num">{{ money(item.balance) }}</span>
              </div>
              <div class="fin-bar-track">
                <span class="fin-bar-fill tone-info" :style="{ width: `${Math.min(100, Math.round(item.share * 100))}%` }"></span>
              </div>
              <div class="fin-aging-meta fin-muted">
                <span>占集团资金 {{ (item.share * 100).toFixed(0) }}%</span>
                <span>折合人民币</span>
              </div>
            </li>
          </ul>
        </section>
      </div>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>未来 7 日头寸预测</h3>
            <p class="fin-muted">按资金计划与已登记指令预测每日净流量与期末余额。</p>
          </div>
          <span class="fin-muted">单位：元</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>日期</th>
                <th class="right">预计流入</th>
                <th class="right">预计流出</th>
                <th class="right">净流量</th>
                <th class="right">预计期末余额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in forecast" :key="item.date">
                <td>{{ item.date }}</td>
                <td class="right fin-num">{{ money(item.inflow) }}</td>
                <td class="right fin-num">{{ money(item.outflow) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': net(item) < 0 }">{{ signedMoney(net(item)) }}</td>
                <td class="right fin-num">{{ money(item.balance) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
