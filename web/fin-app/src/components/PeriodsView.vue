<script setup>
import { computed } from 'vue'
import StatusBadge from './StatusBadge.vue'
import StatusState from './StatusState.vue'
import { periodStatusMeta } from '../constants'
import { money } from '../format'

const props = defineProps({
  periods: { type: Array, default: () => [] },
  selectedPeriod: { type: String, default: '' },
  trial: { type: Object, default: null },
  closeStates: { type: Object, default: () => ({}) },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canClose: { type: Boolean, default: false }
})

const emit = defineEmits(['select', 'close', 'reopen', 'retry'])

const selected = computed(() =>
  props.periods.find(item => item.id === props.selectedPeriod) || props.periods[0] || null
)

const totals = computed(() => props.trial?.totals || {
  openingDebit: 0,
  openingCredit: 0,
  periodDebit: 0,
  periodCredit: 0,
  closingDebit: 0,
  closingCredit: 0
})

const periodDiff = computed(() => Math.round((totals.value.periodDebit - totals.value.periodCredit) * 100) / 100)
const closingDiff = computed(() => Math.round((totals.value.closingDebit - totals.value.closingCredit) * 100) / 100)
const balanced = computed(() => props.trial?.balanced !== false && periodDiff.value === 0 && closingDiff.value === 0)

const checks = computed(() => {
  const row = selected.value
  return [
    { key: 'balanced', label: '试算平衡', ok: balanced.value, detail: balanced.value ? '借贷合计一致' : `差额 ${money(periodDiff.value)}` },
    { key: 'pending', label: '未审核凭证', ok: !row?.pendingCount, detail: row?.pendingCount ? `${row.pendingCount} 张待审核` : '无待审核凭证' },
    { key: 'draft', label: '草稿凭证', ok: !row?.draftCount, detail: row?.draftCount ? `${row.draftCount} 张草稿` : '无草稿凭证' }
  ]
})

const stateOf = period => props.closeStates[period.id] || {
  close: { visible: false, allowed: false, reason: '缺少关账权限' },
  reopen: { visible: false, allowed: false, reason: '缺少关账权限' }
}
</script>

<template>
  <section class="fin-periods">
    <StatusState v-if="loading" state="loading" title="正在加载会计期间…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="期间数据加载失败"
      :description="error"
      @retry="emit('retry')"
    />

    <template v-else>
      <div class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>会计期间</h3>
            <p class="fin-muted">关账前需完成试算平衡并处理全部待审核与草稿凭证；反关账需具备关账权限。</p>
          </div>
          <span class="fin-muted">{{ periods.length }} 个期间</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table fin-period-table">
            <thead>
              <tr>
                <th>期间</th>
                <th>起止日期</th>
                <th>状态</th>
                <th class="right">凭证数</th>
                <th class="right">待审核</th>
                <th class="right">本期借方</th>
                <th class="right">本期贷方</th>
                <th>试算</th>
                <th>关账人</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="item in periods"
                :key="item.id"
                :class="{ selected: selectedPeriod === item.id }"
                @click="emit('select', item.id)"
              >
                <td data-label="期间">
                  <button class="fin-link" type="button" @click.stop="emit('select', item.id)">{{ item.name || item.id }}</button>
                </td>
                <td data-label="起止日期" class="fin-muted">{{ item.startDate }} ~ {{ item.endDate }}</td>
                <td data-label="状态">
                  <StatusBadge
                    :label="periodStatusMeta(item.status).label"
                    :tone="periodStatusMeta(item.status).tone"
                  />
                </td>
                <td data-label="凭证数" class="right fin-num">{{ item.voucherCount || 0 }}</td>
                <td data-label="待审核" class="right fin-num">{{ item.pendingCount || 0 }}</td>
                <td data-label="本期借方" class="right fin-num">{{ money(item.debitTotal) }}</td>
                <td data-label="本期贷方" class="right fin-num">{{ money(item.creditTotal) }}</td>
                <td data-label="试算">
                  <StatusBadge :label="item.balanced === false ? '不平衡' : '平衡'" :tone="item.balanced === false ? 'danger' : 'ok'" outline />
                </td>
                <td data-label="关账人">{{ item.closedBy || '—' }}</td>
                <td data-label="操作" class="right">
                  <button
                    v-if="stateOf(item).close.visible && item.status !== 'CLOSED'"
                    class="fin-btn small"
                    type="button"
                    :disabled="!stateOf(item).close.allowed"
                    :title="stateOf(item).close.reason"
                    :aria-label="`关账 ${item.name || item.id}`"
                    @click.stop="emit('close', item.id)"
                  >
                    关账
                  </button>
                  <button
                    v-else-if="stateOf(item).reopen.visible"
                    class="fin-btn small ghost"
                    type="button"
                    :disabled="!stateOf(item).reopen.allowed"
                    :title="stateOf(item).reopen.reason"
                    :aria-label="`反关账 ${item.name || item.id}`"
                    @click.stop="emit('reopen', item.id)"
                  >
                    反关账
                  </button>
                  <span v-else class="fin-muted">只读</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="fin-trial-layout">
        <div class="fin-card">
          <div class="fin-card-head">
            <div>
              <h3>试算平衡 · {{ selected?.name || selected?.id || '—' }}</h3>
              <p class="fin-muted">期初与期末按科目余额方向汇总，用于关账前校验</p>
            </div>
            <StatusBadge :label="balanced ? '试算平衡' : '试算不平衡'" :tone="balanced ? 'ok' : 'danger'" />
          </div>
          <div class="fin-trial-grid">
            <div class="fin-trial-item">
              <span>期初借方余额</span>
              <b class="fin-num">{{ money(totals.openingDebit) }}</b>
            </div>
            <div class="fin-trial-item">
              <span>期初贷方余额</span>
              <b class="fin-num">{{ money(totals.openingCredit) }}</b>
            </div>
            <div class="fin-trial-item">
              <span>本期借方发生</span>
              <b class="fin-num">{{ money(totals.periodDebit) }}</b>
            </div>
            <div class="fin-trial-item">
              <span>本期贷方发生</span>
              <b class="fin-num">{{ money(totals.periodCredit) }}</b>
            </div>
            <div class="fin-trial-item">
              <span>期末借方余额</span>
              <b class="fin-num">{{ money(totals.closingDebit) }}</b>
            </div>
            <div class="fin-trial-item">
              <span>期末贷方余额</span>
              <b class="fin-num">{{ money(totals.closingCredit) }}</b>
            </div>
          </div>
          <div class="fin-trial-foot">
            <span class="fin-muted">本期差额</span>
            <b class="fin-num" :class="periodDiff === 0 ? 'fin-ok-text' : 'fin-danger-text'">{{ money(periodDiff) }}</b>
            <span class="fin-muted">期末差额</span>
            <b class="fin-num" :class="closingDiff === 0 ? 'fin-ok-text' : 'fin-danger-text'">{{ money(closingDiff) }}</b>
          </div>
        </div>

        <div class="fin-card">
          <div class="fin-card-head">
            <h3>关账检查</h3>
            <span class="fin-muted">{{ selected?.name || '—' }}</span>
          </div>
          <ul class="fin-check-list">
            <li v-for="item in checks" :key="item.key">
              <span class="fin-check-icon" :class="item.ok ? 'ok' : 'warn'">{{ item.ok ? '✓' : '!' }}</span>
              <div>
                <p class="fin-check-label">{{ item.label }}</p>
                <p class="fin-muted fin-check-detail">{{ item.detail }}</p>
              </div>
            </li>
          </ul>
          <div class="fin-trial-actions">
            <button
              v-if="canClose && selected && stateOf(selected).close.visible && selected.status !== 'CLOSED'"
              class="fin-btn primary"
              type="button"
              :disabled="!stateOf(selected).close.allowed"
              :title="stateOf(selected).close.reason"
              @click="emit('close', selected.id)"
            >
              关账 {{ selected.name || selected.id }}
            </button>
            <button
              v-else-if="canClose && selected && stateOf(selected).reopen.visible"
              class="fin-btn"
              type="button"
              :disabled="!stateOf(selected).reopen.allowed"
              :title="stateOf(selected).reopen.reason"
              @click="emit('reopen', selected.id)"
            >
              反关账 {{ selected.name || selected.id }}
            </button>
            <span v-else class="fin-muted fin-trial-tip">缺少 fin:period:close 权限，仅可查看试算平衡结果。</span>
          </div>
          <p v-if="selected && !stateOf(selected).close.allowed && stateOf(selected).close.visible" class="fin-muted fin-trial-tip">
            {{ stateOf(selected).close.reason }}
          </p>
        </div>
      </div>
    </template>
  </section>
</template>
