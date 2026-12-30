<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { compactCurrency, currency, integer, percent, timelineTime } from '../format'

const props = defineProps({
  overview: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  period: { type: String, default: '' }
})

const emit = defineEmits(['retry', 'open-asset', 'navigate'])

const totals = computed(() => props.overview?.totals || {})
const byCategory = computed(() =>
  [...(props.overview?.byCategory || [])].sort((a, b) => b.originalValue - a.originalValue)
)
const byStatus = computed(() => props.overview?.byStatus || [])
const byDepartment = computed(() =>
  [...(props.overview?.byDepartment || [])].sort((a, b) => b.netValue - a.netValue).slice(0, 6)
)
const movements = computed(() => props.overview?.recentMovements || [])
const depreciationPosted = computed(() => Boolean(props.overview?.depreciation?.posted))
const inventoryInfo = computed(() => props.overview?.inventory || {})

const netValueRatio = computed(() => {
  const original = Number(totals.value.originalValue) || 0
  return original ? (Number(totals.value.netValue) || 0) / original : 0
})

const maxDeptValue = computed(() =>
  byDepartment.value.reduce((max, item) => Math.max(max, item.netValue || 0), 0)
)
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在汇总资产台账…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="资产总览加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else-if="overview">
    <section class="eam-stat-grid">
      <article class="eam-stat">
        <p class="eam-stat-label">在册资产</p>
        <p class="eam-stat-value">{{ integer(totals.count) }} <span style="font-size: 12px; color: #6d7f84;">项</span></p>
        <div class="eam-stat-foot">
          <span>在库 {{ integer(totals.idleCount) }} · 借出 {{ integer(totals.borrowedCount) }}</span>
          <span class="eam-stat-trend">已处置 {{ integer(totals.disposedCount) }}</span>
        </div>
      </article>

      <article class="eam-stat">
        <p class="eam-stat-label">资产原值</p>
        <p class="eam-stat-value is-currency">{{ compactCurrency(totals.originalValue) }}</p>
        <div class="eam-stat-foot">
          <span>累计折旧 {{ compactCurrency(totals.accumulatedDepreciation) }}</span>
          <span>净值率 {{ percent(netValueRatio) }}</span>
        </div>
      </article>

      <article class="eam-stat">
        <p class="eam-stat-label">账面净值</p>
        <p class="eam-stat-value is-currency">{{ compactCurrency(totals.netValue) }}</p>
        <div class="eam-stat-foot">
          <span>原值扣减累计折旧</span>
          <span class="eam-num">{{ currency(totals.netValue) }}</span>
        </div>
      </article>

      <article class="eam-stat">
        <p class="eam-stat-label">{{ period || '本月' }} 折旧</p>
        <p class="eam-stat-value is-currency">{{ currency(totals.monthlyDepreciation) }}</p>
        <div class="eam-stat-foot">
          <span :class="depreciationPosted ? 'eam-ok-text' : 'eam-warn-text'">
            {{ depreciationPosted ? '本期已计提' : '本期待计提' }}
          </span>
          <button class="eam-link" type="button" @click="emit('navigate', 'depreciation')">前往折旧</button>
        </div>
      </article>
    </section>

    <div class="eam-overview-split">
      <section class="eam-card">
        <header class="eam-card-head">
          <h2>分类占比</h2>
          <span class="eam-head-note">按购置原值排序 · 共 {{ byCategory.length }} 个分类</span>
        </header>
        <div class="eam-card-body">
          <div v-if="!byCategory.length" class="eam-muted">暂无分类数据</div>
          <div v-else class="eam-share-list">
            <div v-for="item in byCategory" :key="item.categoryId" class="eam-share-row">
              <span class="eam-share-name" :title="item.name">{{ item.name }}</span>
              <span class="eam-share-track">
                <span
                  class="eam-share-fill"
                  :style="{ width: `${Math.max(1.5, item.ratio * 100)}%` }"
                ></span>
              </span>
              <span class="eam-share-value">{{ percent(item.ratio) }}</span>
            </div>
          </div>
          <div class="eam-summary-line" style="padding: 12px 0 0; border-top: 1px dashed #e9eeec; margin-top: 12px;">
            <span>资产原值 <strong class="eam-num">{{ currency(totals.originalValue) }}</strong></span>
            <span>净值 <strong class="eam-num">{{ currency(totals.netValue) }}</strong></span>
          </div>
        </div>
      </section>

      <section class="eam-card">
        <header class="eam-card-head">
          <h2>状态分布</h2>
          <span class="eam-head-note">含已处置资产</span>
        </header>
        <div class="eam-card-body">
          <div class="eam-status-grid">
            <div v-for="item in byStatus" :key="item.status" class="eam-status-cell">
              <StatusBadge :value="item.status" />
              <span class="eam-status-count">{{ integer(item.count) }}</span>
            </div>
          </div>
          <div class="eam-inline-note" style="margin-top: 12px;">
            <span aria-hidden="true">◆</span>
            <span>
              盘亏待处置 {{ integer(totals.lostCount) }} 项、维修中 {{ integer(totals.repairingCount) }} 项；
              {{ inventoryInfo.activePlanCount ? `${inventoryInfo.activePlanCount} 个盘点计划进行中，${inventoryInfo.pendingTaskCount} 项待盘` : '当前无进行中的盘点计划' }}。
            </span>
          </div>
        </div>
      </section>
    </div>

    <div class="eam-overview-split">
      <section class="eam-card">
        <header class="eam-card-head">
          <h2>部门资产净值</h2>
          <span class="eam-head-note">Top {{ byDepartment.length }}</span>
        </header>
        <div class="eam-card-body">
          <div v-if="!byDepartment.length" class="eam-muted">暂无部门数据</div>
          <div v-else class="eam-dept-list">
            <div v-for="item in byDepartment" :key="item.departmentId" class="eam-dept-row">
              <span>{{ item.name }}</span>
              <span class="eam-muted">{{ integer(item.count) }} 项</span>
              <span class="eam-num" style="min-width: 108px; text-align: right;">
                {{ compactCurrency(item.netValue) }}
              </span>
              <span style="grid-column: 1 / -1;">
                <span class="eam-share-track" style="display: block; height: 4px;">
                  <span
                    class="eam-share-fill"
                    :style="{ width: `${maxDeptValue ? Math.max(2, (item.netValue / maxDeptValue) * 100) : 0}%` }"
                  ></span>
                </span>
              </span>
            </div>
          </div>
        </div>
      </section>

      <section class="eam-card">
        <header class="eam-card-head">
          <h2>最近资产变更</h2>
          <button class="eam-link" type="button" @click="emit('navigate', 'assets')">查看台账</button>
        </header>
        <div class="eam-card-body" style="padding-top: 6px;">
          <div v-if="!movements.length" class="eam-muted">暂无变更记录</div>
          <div v-else class="eam-movement-list">
            <div v-for="item in movements" :key="item.id" class="eam-movement">
              <time>{{ timelineTime(item.at) }}</time>
              <div>
                <strong>{{ item.title }}</strong>
                <p>
                  <button
                    class="eam-link"
                    type="button"
                    style="font-size: 11.5px;"
                    @click="emit('open-asset', item.assetId)"
                  >{{ item.assetNo }} {{ item.assetName }}</button>
                  <span v-if="item.detail"> · {{ item.detail }}</span>
                </p>
              </div>
            </div>
          </div>
        </div>
      </section>
    </div>
  </template>
  <StatusState v-else state="empty" title="暂无资产数据" description="请确认资产台账已初始化，或切换数据模式后重试。" />
</template>
