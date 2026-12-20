<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { CONTRACT_TYPE_LABELS } from '../constants'
import { compactCurrency, currency, dayText, integer, timelineTime } from '../format'

const props = defineProps({
  overview: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['retry', 'open-contract', 'navigate', 'create'])

const totals = computed(() => props.overview?.totals || {})
const byType = computed(() =>
  [...(props.overview?.byType || [])].sort((a, b) => b.amount - a.amount)
)
const byStatus = computed(() => props.overview?.byStatus || [])
const expiring = computed(() => props.overview?.expiringContracts || [])
const activities = computed(() => props.overview?.recentActivities || [])

function dayTone(days) {
  if (days === null || days === undefined) {
    return ''
  }
  if (days < 0) {
    return 'is-overdue'
  }
  return days <= 7 ? 'is-urgent' : 'is-soon'
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在汇总合同全生命周期数据…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="合同看板加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else-if="overview">
    <section class="grc-stat-grid grc-board-stats">
      <article class="grc-stat">
        <p class="grc-stat-label">合同总数</p>
        <p class="grc-stat-value">{{ integer(totals.count) }} <span style="font-size: 12px; color: #6a7c86;">份</span></p>
        <div class="grc-stat-foot">
          <span>在管 {{ integer(totals.activeCount) }} · 待审批 {{ integer(totals.pendingApprovalCount) }}</span>
          <span class="grc-stat-trend">归档 {{ integer(totals.archivedCount) }}</span>
        </div>
      </article>

      <article class="grc-stat">
        <p class="grc-stat-label">执行中</p>
        <p class="grc-stat-value">{{ integer(totals.activeCount) }} <span style="font-size: 12px; color: #6a7c86;">份</span></p>
        <div class="grc-stat-foot">
          <span>待签署 {{ integer(totals.signPendingCount) }}</span>
          <button class="grc-link" type="button" @click="emit('navigate', 'contracts')">查看列表</button>
        </div>
      </article>

      <article class="grc-stat">
        <p class="grc-stat-label">待审批</p>
        <p class="grc-stat-value">{{ integer(totals.pendingApprovalCount) }} <span style="font-size: 12px; color: #6a7c86;">份</span></p>
        <div class="grc-stat-foot">
          <span>法务 / 财务并行会签</span>
          <span class="grc-stat-trend">待处理</span>
        </div>
      </article>

      <article class="grc-stat">
        <p class="grc-stat-label">即将到期</p>
        <p class="grc-stat-value">{{ integer(totals.expiringCount) }} <span style="font-size: 12px; color: #6a7c86;">份</span></p>
        <div class="grc-stat-foot">
          <span>未来 30 天内到期</span>
          <button class="grc-link" type="button" @click="emit('navigate', 'reminders')">查看提醒</button>
        </div>
      </article>

      <article class="grc-stat is-accent">
        <p class="grc-stat-label">在管合同金额</p>
        <p class="grc-stat-value is-currency">{{ compactCurrency(totals.amount) }}</p>
        <div class="grc-stat-foot">
          <span>{{ currency(totals.amount) }}</span>
          <span class="grc-stat-trend">含执行与待签署</span>
        </div>
      </article>
    </section>

    <div class="grc-board-split">
      <section class="grc-card">
        <header class="grc-card-head">
          <h2>合同类型分布</h2>
          <span class="grc-head-note">按在管金额排序 · {{ byType.length }} 类</span>
        </header>
        <div class="grc-card-body">
          <div v-if="!byType.length" class="grc-muted">暂无类型数据</div>
          <div v-else class="grc-share-list">
            <div v-for="item in byType" :key="item.type" class="grc-share-row grc-type-track">
              <span class="grc-share-name" :title="item.name || CONTRACT_TYPE_LABELS[item.type]">
                {{ item.name || CONTRACT_TYPE_LABELS[item.type] || item.type }}
              </span>
              <span class="grc-share-track">
                <span
                  class="grc-share-fill"
                  :style="{ width: `${Math.max(2, item.ratio * 100)}%` }"
                ></span>
              </span>
              <span class="grc-share-value">{{ integer(item.count) }}</span>
              <span class="grc-num" style="text-align: right; font-size: 11.5px; color: #122433;">
                {{ compactCurrency(item.amount) }}
              </span>
            </div>
          </div>
          <div class="grc-summary-line" style="padding: 12px 0 0; border-top: 1px dashed #e8eef0; margin-top: 12px;">
            <span>合同总金额 <strong class="grc-num">{{ currency(totals.amount) }}</strong></span>
            <span>待审批 <strong>{{ integer(totals.pendingApprovalCount) }}</strong> 份</span>
          </div>
        </div>
      </section>

      <section class="grc-card">
        <header class="grc-card-head">
          <h2>生命周期状态</h2>
          <span class="grc-head-note">起草至归档全链路</span>
        </header>
        <div class="grc-card-body">
          <div class="grc-status-grid">
            <div v-for="item in byStatus" :key="item.status" class="grc-status-cell">
              <StatusBadge :value="item.status" />
              <span class="grc-status-count">{{ integer(item.count) }}</span>
            </div>
          </div>
          <div class="grc-inline-note" style="margin-top: 12px;">
            <span aria-hidden="true">◆</span>
            <span>
              执行中 {{ integer(totals.activeCount) }} 份、待签署 {{ integer(totals.signPendingCount) }} 份；
              未来 30 天有 {{ integer(totals.expiringCount) }} 份合同到期，请提前安排续签或归档。
            </span>
          </div>
        </div>
      </section>
    </div>

    <div class="grc-board-split">
      <section class="grc-card">
        <header class="grc-card-head">
          <h2>即将到期合同</h2>
          <button class="grc-link" type="button" @click="emit('navigate', 'reminders')">全部提醒</button>
        </header>
        <div class="grc-card-body" style="padding-top: 4px;">
          <div v-if="!expiring.length" class="grc-muted">未来 30 天暂无到期合同</div>
          <div v-else class="grc-expiring-list">
            <button
              v-for="item in expiring"
              :key="item.contractId"
              type="button"
              class="grc-expiring-row"
              @click="emit('open-contract', item.contractId)"
            >
              <span class="grc-days" :class="dayTone(item.daysRemaining)">{{ dayText(item.daysRemaining) }}</span>
              <span>
                <span class="grc-expiring-name">{{ item.name }}</span>
                <span class="grc-expiring-sub">
                  {{ item.contractNo }} · {{ item.counterpartyName }} · {{ item.owner }}
                </span>
              </span>
              <span class="grc-expiring-amount grc-num">{{ compactCurrency(item.amount) }}</span>
            </button>
          </div>
        </div>
      </section>

      <section class="grc-card">
        <header class="grc-card-head">
          <h2>最近合同动态</h2>
          <span class="grc-head-note">审批、签署、变更与归档</span>
        </header>
        <div class="grc-card-body" style="padding-top: 6px;">
          <div v-if="!activities.length" class="grc-muted">暂无合同动态</div>
          <div v-else class="grc-movement-list">
            <div v-for="item in activities" :key="item.id" class="grc-movement">
              <time>{{ timelineTime(item.at) }}</time>
              <div>
                <strong>{{ item.title }}</strong>
                <p>
                  <button
                    class="grc-link"
                    type="button"
                    style="font-size: 11.5px;"
                    @click="emit('open-contract', item.contractId)"
                  >{{ item.contractNo }} {{ item.contractName }}</button>
                  <span v-if="item.operator"> · {{ item.operator }}</span>
                  <span v-if="item.detail"> · {{ item.detail }}</span>
                </p>
              </div>
            </div>
          </div>
        </div>
      </section>
    </div>

    <div class="grc-summary-line" style="padding: 4px 0 0;">
      <span>合同数据按租户隔离，金额单位：人民币元</span>
      <span class="grc-muted">到期口径：执行中合同未来 30 天</span>
      <button class="grc-link" type="button" @click="emit('create')">起草新合同</button>
    </div>
  </template>
  <StatusState v-else state="empty" title="暂无合同数据" description="请确认合同库已初始化，或切换数据模式后重试。" />
</template>
