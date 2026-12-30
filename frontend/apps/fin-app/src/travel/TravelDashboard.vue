<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { travelBookingTypeMeta, travelRequestStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const emit = defineEmits(['go'])

const data = ref(null)
const loading = ref(true)
const error = ref('')

const kpis = computed(() => data.value?.kpis || {})
const trend = computed(() => data.value?.trend || [])
const pending = computed(() => data.value?.pending || [])
const upcoming = computed(() => data.value?.upcoming || [])
const maxTrend = computed(() => Math.max(1, ...trend.value.map(item => Math.max(item.amount, item.budget))))

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.travelDashboard()
  } catch (e) {
    error.value = e.message || '差旅看板加载失败'
  } finally {
    loading.value = false
  }
}

function barHeight(value) {
  return `${Math.max(6, (Number(value) || 0) / maxTrend.value * 120)}px`
}

onMounted(load)
</script>

<template>
  <div class="fin-dashboard">
    <StatusState v-if="loading" state="loading" title="正在加载差旅看板…" />
    <StatusState v-else-if="error" state="error" title="差旅看板加载失败" :description="error" @retry="load" />
    <StatusState
      v-else-if="!data"
      state="empty"
      title="暂无差旅数据"
      description="当前租户还没有出差申请与预订记录。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi is-warn">
          <span>待审批申请</span>
          <b class="fin-num">{{ kpis.pending || 0 }}</b>
          <em>已提交待审批的出差申请</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>在途出差</span>
          <b class="fin-num">{{ kpis.traveling || 0 }}</b>
          <em>截至 {{ data.asOfDate }} 正在出差</em>
        </div>
        <div class="fin-kpi">
          <span>本月差旅支出</span>
          <b class="fin-num">{{ money(kpis.monthAmount) }}</b>
          <em>{{ data.currentPeriod }} 机票 / 酒店 / 用车</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>标准内节约</span>
          <b class="fin-num">{{ money(kpis.saved) }}</b>
          <em>按标准内预订估算</em>
        </div>
        <div class="fin-kpi" :class="kpis.overStandard ? 'is-danger' : 'is-ok'">
          <span>超标与待回写</span>
          <b class="fin-num">{{ (kpis.overStandard || 0) + (kpis.writeBackDue || 0) }}</b>
          <em>超标 {{ kpis.overStandard || 0 }} 单 · 待回写 {{ kpis.writeBackDue || 0 }} 期</em>
        </div>
      </section>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>月度差旅支出趋势</h3>
              <p class="fin-muted">对比月度实际差旅支出与预算额度，单位：元。</p>
            </div>
            <span class="fin-muted">最近 6 个月</span>
          </div>
          <div class="fin-trend">
            <div v-for="item in trend" :key="item.month" class="fin-trend-item">
              <div class="fin-trend-bars">
                <span class="fin-trend-bar issued" :style="{ height: barHeight(item.amount) }" :title="`实际 ${money(item.amount)}`"></span>
                <span class="fin-trend-bar collected" :style="{ height: barHeight(item.budget) }" :title="`预算 ${money(item.budget)}`"></span>
              </div>
              <span class="fin-muted">{{ item.month.slice(5) }}月</span>
            </div>
          </div>
          <div class="fin-trend-legend fin-muted">
            <span><i class="fin-legend-dot budget"></i>实际支出</span>
            <span><i class="fin-legend-dot actual"></i>预算额度</span>
          </div>
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>待审批出差申请</h3>
              <p class="fin-muted">审批分离：申请人不可审批本人提交的申请。</p>
            </div>
            <button class="fin-btn small" type="button" @click="emit('go', 'requests')">全部申请</button>
          </div>
          <StatusState
            v-if="!pending.length"
            state="empty"
            title="暂无待审批申请"
            description="所有出差申请均已处理。"
          />
          <div v-else class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>申请人 / 目的地</th>
                  <th>出差日期</th>
                  <th class="right">预算</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in pending" :key="item.id">
                  <td>
                    <span class="fin-cell-main">{{ item.applicant }}</span>
                    <span class="fin-cell-sub fin-muted">{{ item.destination }} · {{ item.department }}</span>
                  </td>
                  <td>
                    <span class="fin-cell-main">{{ item.startDate }} ~ {{ item.endDate }}</span>
                    <span class="fin-cell-sub fin-muted">{{ item.days }} 天</span>
                  </td>
                  <td class="right fin-num">{{ money(item.budget) }}</td>
                  <td><StatusBadge :label="travelRequestStatusMeta(item.status).label" :tone="travelRequestStatusMeta(item.status).tone" /></td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>近期行程与预订</h3>
            <p class="fin-muted">已预订仍未出行的机票、酒店与用车，改签取消请在「预订与变更」处理。</p>
          </div>
          <button class="fin-btn small" type="button" @click="emit('go', 'bookings')">预订管理</button>
        </div>
        <StatusState
          v-if="!upcoming.length"
          state="empty"
          title="暂无待出行预订"
          description="当前没有已预订未出行的行程。"
        />
        <div v-else class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>类型</th>
                <th>行程 / 产品</th>
                <th>出差人</th>
                <th>日期</th>
                <th class="right">金额</th>
                <th>预订状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in upcoming" :key="item.id">
                <td>
                  <span class="fin-badge" :class="`tone-${travelBookingTypeMeta(item.type).tone}`">
                    {{ travelBookingTypeMeta(item.type).label }}
                  </span>
                </td>
                <td>
                  <span class="fin-cell-main">{{ item.title }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.supplier }} · {{ item.requestNo }}</span>
                </td>
                <td>{{ item.traveler }}</td>
                <td>{{ item.departDate }} ~ {{ item.returnDate }}</td>
                <td class="right fin-num">{{ money(item.amount) }}</td>
                <td>
                  <StatusBadge
                    :label="item.status === 'CHANGED' ? '已改签' : '已预订'"
                    :tone="item.status === 'CHANGED' ? 'warn' : 'info'"
                  />
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
