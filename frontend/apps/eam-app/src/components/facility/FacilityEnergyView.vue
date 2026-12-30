<script setup>
import { computed, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { ENERGY_TYPES, ENERGY_TYPE_MAP } from '../../constants'
import { allocationTotals } from '../../facility'
import { amount as formatAmount, integer, percent } from '../../format'

const props = defineProps({
  meters: { type: Array, default: () => [] },
  allocations: { type: Object, default: () => ({ period: '', items: [], totalAmount: 0, totalUsage: 0 }) },
  period: { type: String, default: '' },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  writeState: { type: Object, default: () => ({ visible: false, allowed: false, reason: '' }) }
})

const emit = defineEmits(['change-period', 'read', 'allocate', 'retry'])

const typeFilter = ref('ALL')

const rows = computed(() => props.allocations?.items || [])

const totals = computed(() => allocationTotals(rows.value))

const filteredMeters = computed(() =>
  props.meters.filter(item => typeFilter.value === 'ALL' || item.type === typeFilter.value)
)

const pendingMeters = computed(() => props.meters.filter(item => item.status === 'PENDING'))

function meterMeta(meter) {
  return ENERGY_TYPE_MAP[meter.type] || { label: meter.type, unit: meter.unit, tone: 'gray' }
}
</script>

<template>
  <StatusState v-if="error" state="error" title="能耗与分摊加载失败" :description="error" @retry="emit('retry')" />

  <div v-else class="eam-energy-layout">
    <section class="eam-energy-summary">
      <div class="eam-energy-cell">
        <span>本期分摊金额</span>
        <strong class="eam-num">¥{{ formatAmount(totals.amount) }}</strong>
        <small>{{ period || allocations.period || '—' }} · 按面积 + 人数</small>
      </div>
      <div class="eam-energy-cell">
        <span>分摊用量合计</span>
        <strong class="eam-num">{{ integer(totals.usage) }}</strong>
        <small>电 / 水 / 燃气 / 空调冷量折算</small>
      </div>
      <div class="eam-energy-cell">
        <span>表计数量</span>
        <strong class="eam-num">{{ meters.length }}</strong>
        <small>待抄表 {{ pendingMeters.length }} 个</small>
      </div>
      <div class="eam-energy-cell">
        <span>抄表执行</span>
        <button
          class="eam-btn small primary"
          type="button"
          :disabled="!writeState?.allowed"
          :title="writeState?.allowed ? `按 ${period || allocations.period} 重新计算分摊` : writeState?.reason"
          @click="emit('allocate')"
        >
          执行分摊
        </button>
        <small v-if="!writeState?.visible">{{ writeState?.reason }}</small>
      </div>
    </section>

    <section class="eam-card">
      <header class="eam-card-head">
        <div>
          <h2>能耗抄表</h2>
          <span class="eam-head-note">录入本次读数后自动计算本期用量并进入分摊基数</span>
        </div>
        <div class="eam-filters">
          <label class="eam-field">
            <span class="eam-field-label">能源类型</span>
            <select v-model="typeFilter" class="eam-select">
              <option value="ALL">全部类型</option>
              <option v-for="item in ENERGY_TYPES" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
        </div>
      </header>

      <div class="eam-card-body">
        <StatusState v-if="loading && !meters.length" state="loading" title="正在加载能耗表计…" />
        <StatusState
          v-else-if="!filteredMeters.length"
          state="empty"
          title="暂无匹配的能耗表计"
          description="调整能源类型后重试。"
        />
        <div v-else class="eam-meter-grid">
          <article v-for="meter in filteredMeters" :key="meter.id" class="eam-meter-card">
            <header>
              <div>
                <strong>{{ meter.name }}</strong>
                <span class="eam-cell-no">{{ meter.meterNo }}</span>
              </div>
              <span class="eam-badge" :class="meterMeta(meter).tone">{{ meterMeta(meter).label }}</span>
            </header>
            <dl class="eam-meter-kv">
              <div>
                <dt>上次读数</dt>
                <dd class="eam-num">{{ integer(meter.previousReading) }}</dd>
              </div>
              <div>
                <dt>本次读数</dt>
                <dd class="eam-num">{{ integer(meter.lastReading) }}</dd>
              </div>
              <div>
                <dt>本期用量</dt>
                <dd class="eam-num">
                  {{ integer(meter.periodUsage) }} <small>{{ meter.unit }}</small>
                </dd>
              </div>
            </dl>
            <footer>
              <span class="eam-muted">{{ meter.buildingName }} · {{ meter.scope }}</span>
              <div style="display: flex; align-items: center; gap: 6px;">
                <span v-if="meter.status === 'PENDING'" class="eam-badge warn">待抄表</span>
                <button
                  class="eam-btn small"
                  type="button"
                  :disabled="!writeState?.allowed"
                  :title="writeState?.allowed ? '录入本次读数' : writeState?.reason"
                  @click="emit('read', meter)"
                >
                  抄表
                </button>
              </div>
            </footer>
          </article>
        </div>
      </div>
    </section>

    <section class="eam-table-wrap">
      <div class="eam-seat-toolbar">
        <div>
          <h2>能耗分摊</h2>
          <span class="eam-muted">{{ period || allocations.period }} · 按部门分摊，比例合计 100%</span>
        </div>
        <div class="eam-filters">
          <label class="eam-field">
            <span class="eam-field-label">分摊期间</span>
            <input
              class="eam-input"
              type="month"
              :value="period || allocations.period"
              style="width: 150px;"
              @change="emit('change-period', $event.target.value)"
            />
          </label>
        </div>
      </div>

      <table class="eam-table" aria-label="能耗分摊">
        <thead>
          <tr>
            <th style="width: 150px;">部门</th>
            <th>分摊范围</th>
            <th style="width: 120px;" class="eam-cell-amount">用量</th>
            <th style="width: 90px;" class="eam-cell-amount">比例</th>
            <th style="width: 130px;" class="eam-cell-amount">分摊金额</th>
            <th style="width: 120px;">分摊方式</th>
            <th style="width: 86px;">状态</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <td><strong>{{ row.department }}</strong></td>
            <td>{{ row.scope }}</td>
            <td class="eam-cell-amount eam-num">{{ integer(row.usage) }}</td>
            <td class="eam-cell-amount eam-num">{{ percent(row.ratio, 0) }}</td>
            <td class="eam-cell-amount eam-num">¥{{ formatAmount(row.amount) }}</td>
            <td>{{ row.method }}</td>
            <td>
              <StatusBadge :label="row.status === 'POSTED' ? '已过账' : '草稿'" :tone="row.status === 'POSTED' ? 'ok' : 'gray'" />
            </td>
          </tr>
          <tr v-if="!rows.length">
            <td colspan="7" class="eam-muted" style="text-align: center; padding: 26px;">
              当前期间暂无分摊数据，请选择其他期间或执行分摊。
            </td>
          </tr>
        </tbody>
        <tfoot v-if="rows.length">
          <tr>
            <td colspan="4" style="text-align: right; color: #6b7e81;">合计</td>
            <td class="eam-cell-amount eam-num"><strong>¥{{ formatAmount(totals.amount) }}</strong></td>
            <td colspan="2"></td>
          </tr>
        </tfoot>
      </table>
    </section>
  </div>
</template>
