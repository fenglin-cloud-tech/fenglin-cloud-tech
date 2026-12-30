<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { DEPRECIATION_METHOD_LABELS } from '../constants'
import { currency, integer, periodText, shiftPeriod, timelineTime } from '../format'

const props = defineProps({
  period: { type: String, default: '' },
  preview: { type: Object, default: null },
  runs: { type: Array, default: () => [] },
  runDetail: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  runsLoading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  runsError: { type: String, default: '' },
  runState: { type: Object, default: () => ({ visible: false, allowed: false, reason: '' }) },
  running: { type: Boolean, default: false }
})

const emit = defineEmits(['change-period', 'refresh', 'run', 'view-run', 'close-run-detail', 'retry'])

const items = computed(() => props.preview?.items || [])

const normalItems = computed(() => items.value.filter(item => item.status === 'NORMAL'))

const skippedItems = computed(() => items.value.filter(item => item.status === 'SKIPPED'))

const netValueTotal = computed(() =>
  normalItems.value.reduce((sum, item) => sum + (Number(item.netValueAfter) || 0), 0)
)

const runDisabledReason = computed(() => {
  if (!props.runState?.visible) {
    return '缺少折旧计提权限'
  }
  return props.runState?.allowed ? '' : props.runState?.reason || '当前不可执行'
})

function switchPeriod(offset) {
  emit('change-period', shiftPeriod(props.period, offset))
}
</script>

<template>
  <section class="eam-toolbar">
    <div class="eam-period-bar">
      <label class="eam-field">
        <span class="eam-field-label">计提期间</span>
        <input
          class="eam-input"
          type="month"
          :value="period"
          aria-label="折旧计提期间"
          @change="emit('change-period', $event.target.value)"
        />
      </label>
      <button class="eam-btn small ghost" type="button" @click="switchPeriod(-1)">上一月</button>
      <button class="eam-btn small ghost" type="button" @click="switchPeriod(1)">下一月</button>
      <span class="eam-muted" style="font-size: 11.5px;">
        {{ periodText(period) }} · 预览按分类政策逐项测算
      </span>
    </div>
    <div class="eam-toolbar-right">
      <button class="eam-btn small" type="button" @click="emit('refresh')">重新预览</button>
      <button
        v-if="runState?.visible"
        class="eam-btn small primary"
        type="button"
        :disabled="!runState.allowed || running"
        :title="runDisabledReason"
        @click="emit('run')"
      >
        {{ running ? '计提中…' : '执行计提' }}
      </button>
    </div>
  </section>

  <StatusState v-if="error" state="error" title="折旧预览加载失败" :description="error" @retry="emit('retry')" />
  <StatusState v-else-if="loading && !preview" state="loading" title="正在测算本期折旧…" />
  <template v-else-if="preview">
    <div v-if="preview.alreadyRun" class="eam-inline-note" style="margin-bottom: 12px;">
      <span aria-hidden="true">◆</span>
      <span>{{ periodText(period) }} 已完成计提，以下为历史测算结果，可在下方批次中查看明细。</span>
    </div>

    <section class="eam-preview-summary">
      <div class="eam-preview-cell">
        <span>应计提资产</span>
        <strong>{{ integer(preview.assetCount) }} <small style="font-size: 11px; color: #6d7f84;">项</small></strong>
      </div>
      <div class="eam-preview-cell">
        <span>本期计提金额</span>
        <strong style="color: #b06a35;">{{ currency(preview.amount) }}</strong>
      </div>
      <div class="eam-preview-cell">
        <span>计提后净值合计</span>
        <strong>{{ currency(netValueTotal) }}</strong>
      </div>
    </section>

    <div class="eam-summary-line">
      <span>明细 <strong>{{ items.length }}</strong> 项</span>
      <span>跳过 <strong>{{ integer(preview.skippedCount) }}</strong> 项（已达净残值或不计提）</span>
      <span class="eam-muted">折旧政策：年限平均法，按月计提</span>
    </div>

    <div class="eam-table-wrap">
      <table class="eam-table" aria-label="折旧计提预览">
        <thead>
          <tr>
            <th style="width: 132px;">资产编号</th>
            <th>资产名称</th>
            <th style="width: 92px;">分类</th>
            <th style="width: 112px;">折旧方法</th>
            <th class="eam-cell-amount" style="width: 112px;">本期折旧</th>
            <th class="eam-cell-amount" style="width: 124px;">计提后累计</th>
            <th class="eam-cell-amount" style="width: 120px;">计提后净值</th>
            <th style="width: 108px;">状态</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.assetId">
            <td class="eam-cell-no">{{ item.assetNo }}</td>
            <td>
              <div class="eam-cell-main">
                <strong>{{ item.name }}</strong>
                <span v-if="item.reason" class="eam-cell-sub">{{ item.reason }}</span>
              </div>
            </td>
            <td>{{ item.categoryName || '—' }}</td>
            <td>{{ DEPRECIATION_METHOD_LABELS[item.method] || item.method }}</td>
            <td class="eam-cell-amount eam-num">{{ currency(item.amount) }}</td>
            <td class="eam-cell-amount eam-num">{{ currency(item.accumulatedAfter) }}</td>
            <td class="eam-cell-amount eam-num">{{ currency(item.netValueAfter) }}</td>
            <td>
              <StatusBadge
                :value="item.status === 'NORMAL' ? 'IN_PROGRESS' : 'DRAFT'"
                kind="plan"
                :label="item.status === 'NORMAL' ? (preview.alreadyRun ? '已计提' : '待计提') : '跳过'"
                :tone="item.status === 'NORMAL' ? (preview.alreadyRun ? 'ok' : 'warn') : 'gray'"
              />
            </td>
          </tr>
          <tr v-if="!items.length">
            <td colspan="8" class="eam-muted" style="text-align: center; padding: 22px;">
              本期没有可计提的资产
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <section class="eam-card" style="margin-top: 14px;">
      <header class="eam-card-head">
        <h2>历史计提批次</h2>
        <span class="eam-head-note">最近 12 个期间</span>
      </header>
      <div class="eam-card-body" style="padding: 0;">
        <StatusState v-if="runsError" state="error" title="计提批次加载失败" :description="runsError" @retry="emit('retry')" />
        <div v-else-if="runsLoading" class="eam-skeleton" style="padding: 14px 16px;">
          <span></span><span></span><span></span>
        </div>
        <div v-else-if="!runs.length" class="eam-muted" style="padding: 18px 16px;">
          暂无历史计提批次
        </div>
        <div v-else class="eam-run-list">
          <div v-for="run in runs" :key="run.id" class="eam-run-row">
            <div>
              <strong>{{ periodText(run.period) }}</strong>
              <span class="eam-muted" style="margin-left: 10px; font-size: 11.5px;">
                {{ timelineTime(run.runAt) }} · {{ run.operator }}
              </span>
            </div>
            <div style="display: flex; align-items: center; gap: 16px;">
              <span class="eam-muted">{{ integer(run.assetCount) }} 项</span>
              <span class="eam-num">{{ currency(run.amount) }}</span>
              <StatusBadge :value="run.status" kind="plan" label="已计提" tone="ok" />
              <button class="eam-link" type="button" @click="emit('view-run', run.id)">明细</button>
            </div>
          </div>
        </div>
      </div>
    </section>

    <section v-if="runDetail" class="eam-card" style="margin-top: 14px;">
      <header class="eam-card-head">
        <h2>{{ periodText(runDetail.period) }} 计提明细</h2>
        <button class="eam-link" type="button" @click="emit('close-run-detail')">收起</button>
      </header>
      <div class="eam-card-body" style="padding: 0; overflow-x: auto;">
        <table class="eam-table" aria-label="计提批次明细">
          <thead>
            <tr>
              <th style="width: 132px;">资产编号</th>
              <th>资产名称</th>
              <th style="width: 100px;">分类</th>
              <th class="eam-cell-amount">本期折旧</th>
              <th class="eam-cell-amount">累计折旧</th>
              <th class="eam-cell-amount">账面净值</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in runDetail.items || []" :key="item.assetId || item.assetNo">
              <td class="eam-cell-no">{{ item.assetNo }}</td>
              <td>{{ item.name }}</td>
              <td>{{ item.categoryName || '—' }}</td>
              <td class="eam-cell-amount eam-num">{{ currency(item.amount ?? item.monthlyDepreciation) }}</td>
              <td class="eam-cell-amount eam-num">{{ currency(item.accumulatedAfter ?? item.accumulated) }}</td>
              <td class="eam-cell-amount eam-num">{{ currency(item.netValueAfter ?? item.netValue) }}</td>
            </tr>
            <tr v-if="!(runDetail.items || []).length">
              <td colspan="6" class="eam-muted" style="text-align: center; padding: 20px;">
                该批次未返回明细，请在后端补齐 items 字段
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <p class="eam-muted" style="margin-top: 12px; font-size: 11.5px;">
      本期跳过 {{ skippedItems.length }} 项；计提执行后不可重复操作，如需更正请由财务在总账侧冲销。
    </p>
  </template>
  <StatusState v-else state="empty" title="暂无折旧数据" />
</template>
