<script setup>
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import { FOLLOW_UP_CHANNELS, RISK_LEVEL_MAP } from '../../constants'
import { riskFollowUpState } from '../../permissions'
import { formatDateTime, formatNumber, formatRelative } from '../../format'

const props = defineProps({
  refreshToken: { type: Number, default: 0 }
})

const { client, showToast } = inject('ai')

const overview = ref(null)
const loading = ref(false)
const error = ref('')

const level = ref('ALL')
const owner = ref('')
const keyword = ref('')

const selectedId = ref('')
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')

const followUpOpen = ref(false)
const followUpBusy = ref(false)
const followUpForm = ref({ channel: 'PHONE', note: '', result: '', nextAction: '' })

let searchTimer = null

const customers = computed(() => overview.value?.items || [])
const board = computed(() => overview.value?.board || [])
const drivers = computed(() => overview.value?.drivers || [])
const owners = computed(() => overview.value?.owners || [])
const total = computed(() => overview.value?.total || 0)
const maxDriver = computed(() => Math.max(1, ...drivers.value.map(item => item.contribution)))
const followUpState = computed(() => riskFollowUpState({ customer: detail.value }))
// 契约未提供风险跟进端点：真实模式下禁用跟进录入，跟进动作回到 CRM 客户成功流程
const realMode = computed(() => !client.value.mock)
const canFollowUp = computed(() =>
  followUpState.value.allowed && detail.value?.status !== 'RESOLVED' && !realMode.value)
const followUpBlockedReason = computed(() =>
  realMode.value ? '真实模式下跟进记录由 CRM 客户成功流程维护，智能域契约未提供写入端点' : followUpState.value.reason)

function metricOr(value, suffix = '') {
  return value === null || value === undefined ? '—' : `${formatNumber(value, 0)}${suffix}`
}

function levelMeta(value) {
  return RISK_LEVEL_MAP[value] || RISK_LEVEL_MAP.LOW
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    overview.value = await client.value.riskCustomers({
      level: level.value,
      owner: owner.value,
      keyword: keyword.value.trim()
    })
    if (selectedId.value) {
      const exists = customers.value.some(item => item.id === selectedId.value)
      if (!exists) {
        closeDetail()
      }
    }
  } catch (e) {
    error.value = e.message || '风险名单加载失败'
  } finally {
    loading.value = false
  }
}

async function openDetail(customer) {
  selectedId.value = customer.id
  detail.value = null
  detailError.value = ''
  detailLoading.value = true
  try {
    detail.value = await client.value.riskCustomer(customer.id)
  } catch (e) {
    detailError.value = e.message || '客户风险详情加载失败'
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  selectedId.value = ''
  detail.value = null
  detailError.value = ''
  followUpOpen.value = false
}

function setLevel(value) {
  level.value = level.value === value ? 'ALL' : value
  load()
}

function resetFilters() {
  level.value = 'ALL'
  owner.value = ''
  keyword.value = ''
  load()
}

function onKeywordInput(event) {
  keyword.value = event.target.value
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}

function onOwnerChange(event) {
  owner.value = event.target.value
  load()
}

function startFollowUp() {
  if (!canFollowUp.value) {
    showToast(followUpState.value.reason)
    return
  }
  followUpForm.value = { channel: 'PHONE', note: '', result: '', nextAction: '' }
  followUpOpen.value = true
}

async function submitFollowUp() {
  if (!followUpForm.value.note.trim()) {
    showToast('请填写跟进记录后再提交')
    return
  }
  followUpBusy.value = true
  try {
    const result = await client.value.followUpCustomer(selectedId.value, {
      channel: followUpForm.value.channel,
      note: followUpForm.value.note.trim(),
      result: followUpForm.value.result.trim(),
      nextAction: followUpForm.value.nextAction.trim()
    })
    if (result.customer) {
      detail.value = result.customer
    } else if (detail.value) {
      detail.value.followUps.unshift(result.followUp)
      detail.value.status = 'FOLLOWING'
    }
    const target = customers.value.find(item => item.id === selectedId.value)
    if (target) {
      target.status = 'FOLLOWING'
    }
    followUpOpen.value = false
    showToast('跟进记录已写入风险台账，客户状态更新为「跟进中」')
  } catch (e) {
    showToast(e.message || '跟进记录提交失败')
  } finally {
    followUpBusy.value = false
  }
}

function refresh() {
  load()
  if (selectedId.value) {
    openDetail({ id: selectedId.value })
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(searchTimer))
watch(() => props.refreshToken, refresh)
</script>

<template>
  <div class="ai-churn">
    <StatusState
      v-if="loading && !overview"
      state="loading"
      title="正在计算客户流失分层与特征贡献…"
    />
    <StatusState
      v-else-if="error && !overview"
      state="error"
      title="客户流失风险加载失败"
      :description="error"
      @retry="refresh"
    />
    <template v-else>
      <div v-if="error" class="ai-inline-error" role="alert">
        <span>{{ error }}</span>
        <button class="ai-btn small" type="button" @click="refresh">重试</button>
      </div>

      <section class="ai-board">
        <button
          v-for="item in board"
          :key="item.level"
          class="ai-board-card"
          :class="[`tone-${item.tone}`, { active: level === item.level }]"
          type="button"
          @click="setLevel(item.level)"
        >
          <span class="ai-board-label">
            {{ item.label }}
            <em v-if="level === item.level">已筛选</em>
          </span>
          <strong class="ai-board-count">{{ item.count }}<em>家</em></strong>
          <span class="ai-board-meta">占比 {{ item.share }}%<template v-if="item.arr !== null"> · ARR {{ formatNumber(item.arr, 0) }} 万</template></span>
          <span class="ai-board-meta">平均风险分 {{ item.avgScore }}</span>
        </button>
      </section>

      <section class="ai-risk-grid">
        <article class="ai-panel ai-driver-panel">
          <header class="ai-panel-head">
            <div>
              <h2>特征贡献</h2>
              <p class="ai-muted">高风险与中风险客户的平均特征贡献度</p>
            </div>
            <span class="ai-chip">模型 ChurnGuard 2.4</span>
          </header>
          <div class="ai-driver-list">
            <div v-for="driver in drivers" :key="driver.key" class="ai-driver">
              <div class="ai-driver-head">
                <span>{{ driver.label }}</span>
                <b class="ai-num">{{ driver.contribution }}%</b>
              </div>
              <div class="ai-driver-track">
                <i
                  :class="driver.impact === 'RISK' ? 'is-risk' : 'is-safe'"
                  :style="{ width: `${Math.max(6, driver.contribution / maxDriver * 100)}%` }"
                ></i>
              </div>
              <span class="ai-driver-note">
                {{ driver.riskCount }} 家处于风险侧 · 基准 {{ driver.benchmark }}
              </span>
            </div>
          </div>
        </article>

        <article class="ai-panel">
          <header class="ai-panel-head">
            <div>
              <h2>风险名单</h2>
              <p class="ai-muted">{{ total }} 家客户，按流失风险分降序</p>
            </div>
            <button class="ai-btn small" type="button" @click="refresh">刷新</button>
          </header>

          <div class="ai-filter-row">
            <label class="ai-field">
              <span>负责人</span>
              <select :value="owner" aria-label="按负责人筛选" @change="onOwnerChange">
                <option value="">全部负责人</option>
                <option v-for="item in owners" :key="item" :value="item">{{ item }}</option>
              </select>
            </label>
            <label class="ai-search">
              <input
                :value="keyword"
                type="search"
                placeholder="搜索客户、行业或区域"
                aria-label="搜索客户"
                @input="onKeywordInput"
              />
            </label>
            <button class="ai-btn small ghost" type="button" @click="resetFilters">重置</button>
          </div>

          <StatusState v-if="!customers.length" state="empty" title="没有匹配的客户" description="调整风险等级、负责人或关键词后重试。" />
          <div v-else class="ai-table-scroll">
            <table class="ai-table ai-customer-table">
              <thead>
                <tr>
                  <th>客户</th>
                  <th>风险分层</th>
                  <th>风险分</th>
                  <th>ARR（万）</th>
                  <th>负责人</th>
                  <th>到期</th>
                  <th>状态</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="customer in customers"
                  :key="customer.id"
                  :class="{ 'is-selected': selectedId === customer.id }"
                >
                  <td>
                    <div class="ai-cell-main">{{ customer.name }}</div>
                    <div class="ai-cell-sub">{{ customer.industry }} · {{ customer.region }}</div>
                  </td>
                  <td>
                    <span class="ai-tag" :class="`tone-${levelMeta(customer.level).tone}`">
                      {{ levelMeta(customer.level).label }}
                    </span>
                  </td>
                  <td>
                    <div class="ai-score">
                      <b class="ai-num" :class="`tone-${levelMeta(customer.level).tone}`">{{ customer.churnScore }}</b>
                      <span class="ai-score-bar">
                        <i :class="`tone-${levelMeta(customer.level).tone}`" :style="{ width: `${customer.churnScore}%` }"></i>
                      </span>
                    </div>
                  </td>
                  <td class="ai-num">{{ customer.arr === null ? '—' : formatNumber(customer.arr, 0) }}</td>
                  <td>{{ customer.owner || '—' }}</td>
                  <td class="ai-num">{{ customer.renewalDays === null ? '—' : `${customer.renewalDays} 天` }}</td>
                  <td>
                    <span class="ai-tag" :class="customer.status === 'RESOLVED' ? 'is-soft' : customer.status === 'FOLLOWING' ? 'is-info' : 'is-warn'">
                      {{ customer.status === 'RESOLVED' ? '已关闭' : customer.status === 'FOLLOWING' ? '跟进中' : '待跟进' }}
                    </span>
                  </td>
                  <td class="ai-table-action">
                    <button class="ai-btn small ghost" type="button" data-test="risk-view" @click="openDetail(customer)">查看</button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </article>
      </section>

      <p class="ai-footnote">
        分层口径：风险分 ≥ 75 为高风险、45–74 为中风险、&lt; 45 为低风险；特征贡献由 ChurnGuard 2.4 模型按月度滚动校准输出。
      </p>
    </template>

    <div v-if="selectedId" class="ai-drawer-backdrop" @click.self="closeDetail"></div>
    <aside v-if="selectedId" class="ai-drawer ai-risk-drawer" aria-label="客户风险详情">
      <header class="ai-drawer-head">
        <div>
          <span class="ai-drawer-kicker">CUSTOMER RISK</span>
          <h2>{{ detail?.name || '客户风险详情' }}</h2>
          <p v-if="detail" class="ai-muted">
            <template v-if="detail.industry">{{ detail.industry }} · </template>{{ detail.region || '未标注区域' }}<template v-if="detail.owner"> · 负责人 {{ detail.owner }}</template>
          </p>
        </div>
        <button class="ai-icon-btn" type="button" aria-label="关闭详情" @click="closeDetail">×</button>
      </header>

      <StatusState v-if="detailLoading" state="loading" title="正在加载客户画像与风险特征…" />
      <StatusState
        v-else-if="detailError"
        state="error"
        title="客户详情加载失败"
        :description="detailError"
        @retry="openDetail({ id: selectedId })"
      />
      <template v-else-if="detail">
        <div class="ai-risk-hero">
          <div class="ai-risk-score">
            <span>流失风险分</span>
            <strong :class="`tone-${levelMeta(detail.level).tone}`">{{ detail.churnScore }}</strong>
            <span class="ai-tag" :class="`tone-${levelMeta(detail.level).tone}`">{{ levelMeta(detail.level).label }}</span>
          </div>
          <div class="ai-risk-vitals">
            <div><span>健康分</span><b>{{ metricOr(detail.healthScore) }}</b></div>
            <div><span>ARR</span><b>{{ detail.arr === null ? '—' : `${formatNumber(detail.arr, 0)} 万` }}</b></div>
            <div><span>合约到期</span><b>{{ detail.renewalDays === null ? '—' : `${detail.renewalDays} 天` }}</b></div>
            <div><span>活跃账号</span><b>{{ detail.activeUsers === null ? '—' : `${detail.activeUsers}%` }}</b></div>
            <div><span>未结工单</span><b>{{ metricOr(detail.openTickets) }}</b></div>
            <div><span>NPS</span><b>{{ metricOr(detail.nps) }}</b></div>
          </div>
        </div>

        <div v-if="detail.tags.length || detail.contractStart || detail.lastActiveAt" class="ai-detail-tags">
          <span v-for="tag in detail.tags" :key="tag" class="ai-chip">{{ tag }}</span>
          <span v-if="detail.contractStart" class="ai-chip">合约 {{ detail.contractStart }} ~ {{ detail.contractEnd }}</span>
          <span v-if="detail.lastActiveAt" class="ai-chip">最近活跃 {{ formatRelative(detail.lastActiveAt) }}</span>
        </div>

        <section v-if="detail.orderCountRecent !== null" class="ai-detail-block">
          <h3>订单与回款特征</h3>
          <div class="ai-risk-vitals">
            <div><span>近 3 月订单</span><b>{{ metricOr(detail.orderCountRecent) }}</b></div>
            <div><span>前 3 月订单</span><b>{{ metricOr(detail.orderCountPrevious) }}</b></div>
            <div><span>近 3 月金额</span><b>{{ detail.amountRecent === null ? '—' : `${formatNumber(detail.amountRecent, 0)} 元` }}</b></div>
            <div><span>前 3 月金额</span><b>{{ detail.amountPrevious === null ? '—' : `${formatNumber(detail.amountPrevious, 0)} 元` }}</b></div>
            <div><span>投诉次数</span><b>{{ metricOr(detail.complaintCount) }}</b></div>
            <div><span>最近成交期</span><b>{{ detail.lastOrderPeriod || '—' }}</b></div>
          </div>
        </section>

        <section class="ai-detail-block">
          <h3>风险归因</h3>
          <ul class="ai-reason-list">
            <li v-for="(reason, index) in detail.reasons" :key="index">{{ reason }}</li>
          </ul>
        </section>

        <section class="ai-detail-block">
          <h3>特征贡献明细</h3>
          <table class="ai-table ai-feature-table">
            <thead>
              <tr><th>特征</th><th>当前值</th><th>基准</th><th>贡献度</th><th>方向</th></tr>
            </thead>
            <tbody>
              <tr v-for="feature in detail.features" :key="feature.key">
                <td>{{ feature.label }}</td>
                <td class="ai-num">{{ feature.value }}{{ feature.unit }}</td>
                <td class="ai-muted">{{ feature.benchmark }}</td>
                <td class="ai-num">{{ feature.contribution }}%</td>
                <td>
                  <span class="ai-tag" :class="feature.impact === 'RISK' ? 'tone-danger' : 'tone-ok'">
                    {{ feature.impact === 'RISK' ? '风险' : '健康' }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </section>

        <section v-if="detail.suggestions.length" class="ai-detail-block">
          <h3>建议动作</h3>
          <ol class="ai-suggestion-list">
            <li v-for="(item, index) in detail.suggestions" :key="index">{{ item }}</li>
          </ol>
        </section>

        <section v-if="detail.contacts.length" class="ai-detail-block">
          <h3>关键联系人</h3>
          <div class="ai-contact-list">
            <div v-for="contact in detail.contacts" :key="contact.name" class="ai-contact">
              <span class="ai-contact-avatar">{{ contact.name.slice(0, 1) }}</span>
              <div>
                <strong>{{ contact.name }}</strong>
                <span class="ai-muted">{{ contact.title }} · {{ contact.phone }}</span>
              </div>
            </div>
          </div>
        </section>

        <section class="ai-detail-block">
          <div class="ai-detail-block-head">
            <h3>跟进记录</h3>
            <button
              class="ai-btn small primary"
              type="button"
              data-test="risk-followup"
              :disabled="!canFollowUp"
              :title="canFollowUp ? '记录本次跟进动作' : followUpBlockedReason"
              @click="startFollowUp"
            >
              记录跟进
            </button>
          </div>
          <p v-if="!canFollowUp" class="ai-warn-text">{{ followUpBlockedReason }}</p>

          <form v-if="followUpOpen" class="ai-followup-form" @submit.prevent="submitFollowUp">
            <div class="ai-followup-grid">
              <label class="ai-field">
                <span>跟进方式</span>
                <select v-model="followUpForm.channel">
                  <option v-for="item in FOLLOW_UP_CHANNELS" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
              </label>
              <label class="ai-field">
                <span>下一步动作</span>
                <input v-model="followUpForm.nextAction" type="text" placeholder="如：周五前输出续约方案" />
              </label>
            </div>
            <label class="ai-field">
              <span>跟进记录</span>
              <textarea v-model="followUpForm.note" data-test="risk-followup-note" rows="3" placeholder="记录沟通结论、客户诉求与待办事项"></textarea>
            </label>
            <label class="ai-field">
              <span>客户反馈</span>
              <input v-model="followUpForm.result" type="text" placeholder="如：同意安排联合评审" />
            </label>
            <div class="ai-followup-actions">
              <button class="ai-btn primary small" type="submit" data-test="risk-followup-submit" :disabled="followUpBusy">
                {{ followUpBusy ? '提交中…' : '提交跟进' }}
              </button>
              <button class="ai-btn small ghost" type="button" @click="followUpOpen = false">取消</button>
            </div>
          </form>

          <ol v-if="detail.followUps.length" class="ai-timeline">
            <li v-for="item in detail.followUps" :key="item.id">
              <span class="ai-timeline-dot" aria-hidden="true"></span>
              <div class="ai-timeline-head">
                <strong>{{ item.by }}</strong>
                <span class="ai-muted">{{ formatDateTime(item.at) }}</span>
                <span class="ai-chip">{{ FOLLOW_UP_CHANNELS.find(channel => channel.value === item.channel)?.label || item.channel }}</span>
              </div>
              <p>{{ item.note }}</p>
              <p v-if="item.result" class="ai-muted">反馈：{{ item.result }}</p>
            </li>
          </ol>
          <p v-else class="ai-muted">暂无跟进记录，建议在 48 小时内完成首次触达。</p>
        </section>

        <p class="ai-footnote">
          更新于 {{ formatDateTime(detail.updatedAt) }} · 数据来源：客户成功台账、产品埋点与回款流水
        </p>
      </template>
    </aside>
  </div>
</template>
