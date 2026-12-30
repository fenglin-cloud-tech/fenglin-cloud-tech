<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { OPPORTUNITY_STAGES, OPEN_STAGES } from '../../constants'
import { compactCurrency, currency, dateText, percent } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  summary: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['create', 'view', 'advance', 'retry'])

const columns = computed(() => OPPORTUNITY_STAGES.map(stage => {
  const rows = props.items.filter(item => item.stage === stage.value)
  return {
    ...stage,
    rows,
    amount: rows.reduce((total, item) => total + Number(item.amount || 0), 0)
  }
}))

const winRate = computed(() => {
  const won = props.summary?.wonCount || 0
  const lost = props.summary?.lostCount || 0
  return won + lost > 0 ? won / (won + lost) : 0
})

function nextStage(stage) {
  const index = OPEN_STAGES.indexOf(stage)
  if (index === -1 || index === OPEN_STAGES.length - 1) {
    return ''
  }
  return OPEN_STAGES[index + 1]
}

function stageLabel(value) {
  return OPPORTUNITY_STAGES.find(item => item.value === value)?.label || value
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">加权预测金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.weightedAmount) }}</strong>
        <div class="crm-stat-foot"><span>金额 × 赢率</span><span class="crm-muted">{{ summary.open }} 个在谈</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">在谈管道金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.pipelineAmount) }}</strong>
        <div class="crm-stat-foot"><span>未结束商机</span><span class="crm-muted">CNY</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已赢单金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.wonAmount) }}</strong>
        <div class="crm-stat-foot"><span>赢单 {{ summary.wonCount }}</span><span class="crm-danger-text">输单 {{ summary.lostCount }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">30 天内预计成交</span>
        <strong class="crm-stat-value">{{ summary.expectedCloseSoon }}<em class="crm-stat-unit">个</em></strong>
        <div class="crm-stat-foot"><span>需重点跟进</span><span class="crm-warn-text">成交窗口</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">赢单率</span>
        <strong class="crm-stat-value">{{ percent(winRate, 0) }}</strong>
        <div class="crm-stat-foot"><span>赢单 / 已结单</span><span class="crm-muted">按数量</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="商机操作已按权限收起"
      description="当前角色可查看商机看板，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <span class="crm-muted" style="font-size: 11.5px;">
        阶段推进按「需求确认 → 方案报价 → 商务谈判」线性流转，赢单/输单须填写原因；卡片金额与概率实时影响加权预测。
      </span>
      <button v-if="actions.create?.visible" class="crm-btn copper" type="button" @click="emit('create')">
        + 新建商机
      </button>
      <span v-else class="crm-muted" style="font-size: 11px;">无新建权限 · 仅可查看</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载商机看板…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <div v-else class="crm-kanban">
      <div v-for="column in columns" :key="column.value" class="crm-kanban-col">
        <div class="crm-kanban-head">
          <div>
            <strong>{{ column.label }}</strong>
            <em> · {{ column.rows.length }} 个</em>
          </div>
          <span class="crm-num" style="font-size: 10.5px;">{{ compactCurrency(column.amount) }}</span>
        </div>
        <div class="crm-kanban-body">
          <div
            v-for="item in column.rows"
            :key="item.id"
            class="crm-kanban-card"
            role="button"
            tabindex="0"
            @click="emit('view', item)"
            @keyup.enter="emit('view', item)"
          >
            <div class="crm-kanban-name">{{ item.name }}</div>
            <div class="crm-kanban-account">{{ item.accountName }} · {{ item.owner }}</div>
            <div class="crm-kanban-amount">{{ currency(item.amount) }}</div>
            <div class="crm-progress">
              <span :style="`width: ${Math.round(Number(item.probability || 0) * 100)}%`"></span>
            </div>
            <div class="crm-kanban-meta">
              <span>赢率 {{ percent(item.probability, 0) }}</span>
              <span>预测 {{ compactCurrency(item.weightedAmount) }}</span>
            </div>
            <div class="crm-kanban-meta">
              <span>预计 {{ dateText(item.expectedCloseDate) }}</span>
              <span v-if="item.competitorCount">竞对 {{ item.competitorCount }}</span>
            </div>
            <div v-if="item.stage === 'WON' || item.stage === 'LOST'" class="crm-kanban-meta">
              <StatusBadge kind="stage" :value="item.stage" />
              <span style="overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
                {{ item.stage === 'WON' ? item.winReason : item.lossReason || '—' }}
              </span>
            </div>
            <div
              v-else-if="actions.forOpp?.(item).advance?.visible && nextStage(item.stage)"
              style="margin-top: 8px;"
              @click.stop
            >
              <button
                class="crm-btn small"
                type="button"
                :disabled="!actions.forOpp(item).advance.allowed"
                :title="actions.forOpp(item).advance.reason"
                @click="emit('advance', { item, stage: nextStage(item.stage) })"
              >
                推进至{{ stageLabel(nextStage(item.stage)) }}
              </button>
            </div>
          </div>
          <div v-if="!column.rows.length" class="crm-kanban-empty">暂无商机</div>
        </div>
      </div>
    </div>
  </section>
</template>
