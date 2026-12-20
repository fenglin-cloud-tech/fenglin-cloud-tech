<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { budgetCheckLevelMeta, budgetVersionStatusMeta, percentText } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref(null)
const loading = ref(true)
const error = ref('')

const kpis = computed(() => data.value?.kpis || {})
const models = computed(() => data.value?.models || [])
const alerts = computed(() => data.value?.alerts || [])
const checks = computed(() => data.value?.checks || [])
const trend = computed(() => data.value?.trend || [])
const maxTrend = computed(() => Math.max(1, ...trend.value.map(item => Math.max(item.budget, item.actual))))

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.budgetDashboard()
  } catch (e) {
    error.value = e.message || '预算看板加载失败'
  } finally {
    loading.value = false
  }
}

function barWidth(ratio) {
  return `${Math.min(100, Math.max(0, Number(ratio) || 0))}%`
}

function alertTone(level) {
  return level === 'exceeded' ? 'danger' : 'warn'
}

onMounted(load)
</script>

<template>
  <div class="fin-dashboard">
    <StatusState v-if="loading" state="loading" title="正在加载预算看板…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="预算看板加载失败"
      :description="error"
      @retry="load"
    />
    <StatusState
      v-else-if="!data"
      state="empty"
      title="暂无预算数据"
      description="当前租户还没有全面预算模型，创建预算模型后即可查看看板。"
    />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>年度预算总额</span>
          <b class="fin-num">{{ money(kpis.totalBudget) }}</b>
          <em>{{ kpis.modelCount || 0 }} 个模型 · {{ kpis.versionCount || 0 }} 个版本</em>
        </div>
        <div class="fin-kpi">
          <span>预算占用</span>
          <b class="fin-num">{{ money(kpis.occupied) }}</b>
          <em>已提交未实际发生</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>实际执行</span>
          <b class="fin-num">{{ money(kpis.actual) }}</b>
          <em>执行率 {{ percentText(kpis.executionRate) }}</em>
        </div>
        <div class="fin-kpi">
          <span>可用预算</span>
          <b class="fin-num">{{ money(kpis.available) }}</b>
          <em>截至 {{ data.asOfDate }}</em>
        </div>
        <div class="fin-kpi" :class="kpis.exceededCount ? 'is-danger' : 'is-warn'">
          <span>预算预警</span>
          <b class="fin-num">{{ (kpis.warningCount || 0) + (kpis.exceededCount || 0) }}</b>
          <em>超预算 {{ kpis.exceededCount || 0 }} 条 · 待审批 {{ kpis.pendingApproval || 0 }} 版</em>
        </div>
      </section>

      <div class="fin-dash-grid">
        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>执行趋势</h3>
              <p class="fin-muted">按月度对比预算额度与实际执行，年末为当前版本累计口径。</p>
            </div>
            <span class="fin-muted">单位：元</span>
          </div>
          <div class="fin-trend">
            <div v-for="item in trend" :key="item.month" class="fin-trend-item">
              <div class="fin-trend-bars">
                <span class="fin-trend-bar issued" :style="{ height: `${Math.max(6, (item.budget / maxTrend) * 120)}px` }" :title="`预算 ${money(item.budget)}`"></span>
                <span class="fin-trend-bar collected" :style="{ height: `${Math.max(6, (item.actual / maxTrend) * 120)}px` }" :title="`执行 ${money(item.actual)}`"></span>
              </div>
              <span class="fin-muted">{{ item.month.slice(5) }}月</span>
            </div>
          </div>
          <div class="fin-trend-legend fin-muted">
            <span><i class="fin-legend-dot budget"></i>预算额度</span>
            <span><i class="fin-legend-dot actual"></i>占用 + 实际</span>
          </div>
        </section>

        <section class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>差异与预警</h3>
              <p class="fin-muted">执行率超过 90% 预警，超过 100% 判定超预算。</p>
            </div>
            <span class="fin-badge" :class="alerts.length ? 'tone-danger' : 'tone-ok'">{{ alerts.length }} 条</span>
          </div>
          <StatusState
            v-if="!alerts.length"
            state="empty"
            title="暂无预算预警"
            description="各预算条目执行率均在安全区间内。"
          />
          <ul v-else class="fin-alert-list">
            <li v-for="alert in alerts" :key="`${alert.modelId}-${alert.lineId}`">
              <div class="fin-alert-head">
                <span class="fin-strong">{{ alert.title }}</span>
                <StatusBadge
                  :label="alert.level === 'exceeded' ? '已超预算' : '接近上限'"
                  :tone="alertTone(alert.level)"
                />
              </div>
              <div class="fin-bar-track">
                <span
                  class="fin-bar-fill"
                  :class="`tone-${alertTone(alert.level)}`"
                  :style="{ width: barWidth(alert.rate) }"
                ></span>
              </div>
              <div class="fin-aging-meta fin-muted">
                <span>{{ alert.modelName }} · {{ alert.versionNo }}</span>
                <span>执行率 {{ percentText(alert.rate) }}</span>
              </div>
              <p class="fin-alert-note">{{ alert.detail }}</p>
            </li>
          </ul>
        </section>
      </div>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>模型执行概览</h3>
            <p class="fin-muted">展示各预算模型当前执行版本与预算执行率。</p>
          </div>
          <span class="fin-muted">共 {{ models.length }} 个模型</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>模型</th>
                <th>范围 / 负责人</th>
                <th>当前版本</th>
                <th class="right">预算总额</th>
                <th class="right">占用 + 实际</th>
                <th class="right">可用预算</th>
                <th class="right">执行率</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="model in models" :key="model.id">
                <td>
                  <span class="fin-cell-main">{{ model.name }}</span>
                  <span class="fin-cell-sub fin-muted">{{ model.code }} · {{ model.year }} 年</span>
                </td>
                <td>
                  <span class="fin-cell-main">{{ model.scope }}</span>
                  <span class="fin-cell-sub fin-muted">{{ model.owner }}</span>
                </td>
                <td>
                  <span class="fin-cell-main">{{ model.currentVersionNo }} · {{ budgetVersionStatusMeta(model.currentStatus).label }}</span>
                  <span class="fin-cell-sub fin-muted">{{ model.currentVersionNo ? '当前执行版本' : '暂无版本' }}</span>
                </td>
                <td class="right fin-num">{{ money(model.totals?.budget) }}</td>
                <td class="right fin-num">{{ money(model.totals?.used) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': (model.totals?.available || 0) < 0 }">{{ money(model.totals?.available) }}</td>
                <td class="right fin-num">{{ percentText(model.totals?.rate) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>预算检查结果</h3>
            <p class="fin-muted">汇总当前执行版本的阻断与预警项，提交前也会执行同一套检查。</p>
          </div>
          <span class="fin-badge" :class="checks.length ? 'tone-warn' : 'tone-ok'">{{ checks.length }} 项待处理</span>
        </div>
        <StatusState
          v-if="!checks.length"
          state="empty"
          title="预算检查全部通过"
          description="当前执行版本未发现阻断或预警项。"
        />
        <ul v-else class="fin-check-list">
          <li v-for="check in checks" :key="check.id">
            <span class="fin-check-icon" :class="check.level === 'BLOCK' ? 'warn' : (check.level === 'PASS' ? 'ok' : 'warn')">
              {{ check.level === 'BLOCK' ? '!' : '—' }}
            </span>
            <div class="fin-check-label">
              <b>{{ check.title }}</b>
              <span class="fin-check-detail">{{ check.detail }}</span>
            </div>
            <StatusBadge :label="budgetCheckLevelMeta(check.level).label" :tone="budgetCheckLevelMeta(check.level).tone" />
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>
