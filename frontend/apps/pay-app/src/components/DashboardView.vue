<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { PAYROLL_STATUS_MAP } from '../constants'
import { amount, currency, integer, monthLabel, pctWidth, shortMonth } from '../format'

const props = defineProps({
  overview: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  period: { type: String, default: '' }
})

const emit = defineEmits(['retry', 'navigate'])

const totals = computed(() => props.overview?.totals || {})
const trend = computed(() => props.overview?.trend || [])
const maxTrend = computed(() => Math.max(1, ...trend.value.map(item => Number(item.gross) || 0)))
const runStatus = computed(() => PAYROLL_STATUS_MAP[props.overview?.runStatus] || PAYROLL_STATUS_MAP.DRAFT)

function trendHeight(value) {
  return `${Math.max(8, Math.round((Number(value) / maxTrend.value) * 100))}%`
}

function checkTone(status) {
  return status === 'ok' ? 'ok' : status === 'error' ? 'danger' : 'warn'
}

function checkIcon(status) {
  return status === 'ok' ? '✓' : status === 'error' ? '!' : '△'
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在汇总薪酬看板…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="薪酬看板加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <StatusState
    v-else-if="!overview"
    state="empty"
    title="暂无可展示的薪酬数据"
    description="请先在算薪向导中创建本期薪酬批次并完成试算。"
  >
    <template #action>
      <button class="pay-btn" type="button" @click="emit('navigate', 'wizard')">前往算薪向导</button>
    </template>
  </StatusState>

  <template v-else>
    <div class="pay-board-stats">
      <article class="pay-stat">
        <span class="pay-stat-label">本月应发</span>
        <strong class="pay-stat-value is-currency">{{ currency(totals.gross) }}</strong>
        <footer class="pay-stat-foot">
          <span>{{ monthLabel(period || overview.period) }}</span>
          <span class="pay-stat-trend">人均 {{ amount(totals.avgGross) }}</span>
        </footer>
      </article>
      <article class="pay-stat is-accent">
        <span class="pay-stat-label">本月实发</span>
        <strong class="pay-stat-value is-currency">{{ currency(totals.net) }}</strong>
        <footer class="pay-stat-foot">
          <span>银行代发</span>
          <span class="pay-stat-trend">到账日 25 日</span>
        </footer>
      </article>
      <article class="pay-stat">
        <span class="pay-stat-label">计薪人数</span>
        <strong class="pay-stat-value">{{ integer(totals.headcount) }}<small> 人</small></strong>
        <footer class="pay-stat-foot">
          <span>试用期 1 人</span>
          <span class="pay-stat-trend">银行卡 {{ overview.bank?.accountCount || 0 }} 张有效</span>
        </footer>
      </article>
      <article class="pay-stat">
        <span class="pay-stat-label">个人所得税</span>
        <strong class="pay-stat-value is-currency">{{ currency(totals.tax) }}</strong>
        <footer class="pay-stat-foot">
          <span>累计预扣法</span>
          <span class="pay-stat-trend">专项扣除已同步</span>
        </footer>
      </article>
      <article class="pay-stat">
        <span class="pay-stat-label">社保公积金</span>
        <strong class="pay-stat-value is-currency">{{ currency(totals.socialTotal) }}</strong>
        <footer class="pay-stat-foot">
          <span>单位 + 个人</span>
          <span class="pay-stat-trend">单位 {{ amount(totals.socialCompany) }}</span>
        </footer>
      </article>
    </div>

    <div class="pay-board-split">
      <section class="pay-card">
        <header class="pay-card-head">
          <h2>部门薪酬分布</h2>
          <span class="pay-head-note">按应发合计 · {{ overview.byDepartment.length }} 个部门</span>
        </header>
        <div class="pay-card-body">
          <div v-if="!overview.byDepartment.length" class="pay-muted" style="padding: 12px 0;">
            本期暂无部门薪酬数据。
          </div>
          <div v-for="dept in overview.byDepartment" :key="dept.departmentId" class="pay-dept-row">
            <div class="pay-dept-main">
              <strong>{{ dept.name }}</strong>
              <span class="pay-muted">{{ dept.headcount }} 人</span>
            </div>
            <span class="pay-share-track">
              <span class="pay-share-fill" :style="{ width: pctWidth(dept.ratio) }"></span>
            </span>
            <span class="pay-dept-amount pay-num">{{ amount(dept.gross) }}</span>
            <span class="pay-dept-ratio pay-num">{{ pctWidth(dept.ratio) }}</span>
          </div>
        </div>
      </section>

      <section class="pay-card">
        <header class="pay-card-head">
          <h2>算薪进度</h2>
          <StatusBadge :label="runStatus.label" :tone="runStatus.tone" />
        </header>
        <div class="pay-card-body">
          <ol class="pay-check-list">
            <li v-for="check in overview.checks" :key="check.key" class="pay-check-item">
              <span class="pay-check-dot" :class="checkTone(check.status)">{{ checkIcon(check.status) }}</span>
              <div>
                <strong>{{ check.label }}</strong>
                <p class="pay-muted">{{ check.detail }}</p>
              </div>
            </li>
          </ol>
          <button class="pay-btn small" type="button" style="margin-top: 10px;" @click="emit('navigate', 'wizard')">
            进入算薪向导
          </button>
        </div>
      </section>
    </div>

    <div class="pay-board-split-3">
      <section class="pay-card">
        <header class="pay-card-head">
          <h2>近 6 期应发趋势</h2>
          <span class="pay-head-note">单位：元</span>
        </header>
        <div class="pay-card-body">
          <div class="pay-trend">
            <div v-for="item in trend" :key="item.period" class="pay-trend-col">
              <span class="pay-trend-value pay-num">{{ Math.round(item.gross / 1000) }}k</span>
              <span class="pay-trend-bar" :style="{ height: trendHeight(item.gross) }"></span>
              <span class="pay-trend-label">{{ shortMonth(item.period) }}</span>
            </div>
            <div v-if="overview.totals" class="pay-trend-col is-current">
              <span class="pay-trend-value pay-num">{{ Math.round(overview.totals.gross / 1000) }}k</span>
              <span class="pay-trend-bar" :style="{ height: trendHeight(overview.totals.gross) }"></span>
              <span class="pay-trend-label">本期</span>
            </div>
          </div>
        </div>
      </section>

      <section class="pay-card">
        <header class="pay-card-head">
          <h2>待办与风险</h2>
          <span class="pay-head-note">{{ overview.totals.warningCount }} 项待确认</span>
        </header>
        <div class="pay-card-body" style="padding-top: 4px; padding-bottom: 6px;">
          <button
            v-for="todo in overview.todos"
            :key="todo.id"
            class="pay-todo-row"
            type="button"
            @click="emit('navigate', todo.tab || 'dashboard')"
          >
            <span class="pay-todo-tone" :class="todo.tone" aria-hidden="true"></span>
            <span class="pay-todo-main">
              <strong>{{ todo.title }}</strong>
              <span class="pay-muted">{{ todo.detail }}</span>
            </span>
          </button>
        </div>
      </section>

      <section class="pay-card">
        <header class="pay-card-head">
          <h2>发放与代发</h2>
          <span class="pay-head-note">本月</span>
        </header>
        <div class="pay-card-body">
          <dl class="pay-mini-kv">
            <div>
              <dt>主代发行</dt>
              <dd>{{ overview.bank?.bankName || '—' }}</dd>
            </div>
            <div>
              <dt>有效工资卡</dt>
              <dd class="pay-num">{{ overview.bank?.accountCount || 0 }} 张</dd>
            </div>
            <div>
              <dt>异常账户</dt>
              <dd class="pay-num" :class="{ 'pay-danger-text': overview.bank?.invalidCount }">
                {{ overview.bank?.invalidCount || 0 }} 张
              </dd>
            </div>
            <div>
              <dt>发薪日</dt>
              <dd>{{ overview.periodMeta?.payDate || '2026-12-25' }}</dd>
            </div>
          </dl>
          <button class="pay-btn small" type="button" @click="emit('navigate', 'bank')">前往银行代发</button>
        </div>
      </section>
    </div>
  </template>
</template>
