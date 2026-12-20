<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { PAYSLIP_STATUS_MAP } from '../constants'
import { amount, currency, dateTime, maskAccount, monthLabel } from '../format'

const props = defineProps({
  payslips: { type: Array, default: () => [] },
  selected: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  period: { type: String, default: '' },
  periods: { type: Array, default: () => [] },
  employeeId: { type: String, default: '' },
  employeeOptions: { type: Array, default: () => [] },
  isSelfService: { type: Boolean, default: false },
  canExport: { type: Boolean, default: false },
  exporting: { type: Boolean, default: false },
  actionNotice: { type: String, default: '' },
  actionError: { type: String, default: '' }
})

const emit = defineEmits(['period-change', 'employee-change', 'select', 'export', 'retry'])

const statusMeta = computed(() => PAYSLIP_STATUS_MAP[props.selected?.status] || PAYSLIP_STATUS_MAP.SENT)
const earningTotal = computed(() =>
  (props.selected?.earnings || []).reduce((sum, item) => sum + Number(item.amount || 0), 0)
)
const deductionTotal = computed(() =>
  (props.selected?.deductions || []).reduce((sum, item) => sum + Number(item.amount || 0), 0)
)
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载工资条…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="工资条加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else>
    <section class="pay-toolbar">
      <div class="pay-filters">
        <label class="pay-field">
          <span class="pay-field-label">工资条期间</span>
          <select
            class="pay-select"
            :value="period"
            aria-label="选择工资条期间"
            @change="emit('period-change', $event.target.value)"
          >
            <option v-for="item in periods" :key="item.period" :value="item.period">
              {{ item.label }}{{ item.status === 'LOCKED' ? ' · 已锁定' : '' }}
            </option>
          </select>
        </label>
        <label v-if="!isSelfService" class="pay-field">
          <span class="pay-field-label">员工</span>
          <select
            class="pay-select"
            :value="employeeId"
            aria-label="选择员工"
            @change="emit('employee-change', $event.target.value)"
          >
            <option value="">全部员工</option>
            <option v-for="item in employeeOptions" :key="item.id" :value="item.id">
              {{ item.name }} · {{ item.department }}
            </option>
          </select>
        </label>
      </div>
      <div class="pay-toolbar-right">
        <span v-if="isSelfService" class="pay-muted">员工自助 · 仅本人工资条</span>
        <button
          v-if="canExport"
          class="pay-btn primary"
          type="button"
          :disabled="exporting"
          @click="emit('export')"
        >
          {{ exporting ? '导出中…' : '导出工资条' }}
        </button>
      </div>
    </section>

    <p v-if="actionError" class="pay-dialog-error">{{ actionError }}</p>
    <p v-if="actionNotice" class="pay-inline-note">{{ actionNotice }}</p>

    <StatusState
      v-if="!payslips.length"
      state="empty"
      title="本期暂无工资条"
      description="工资条在薪酬批次锁定后生成，请确认期间已锁定或联系薪酬专员。"
    />

    <div v-else class="pay-payslip-layout">
      <aside class="pay-payslip-list" aria-label="工资条列表">
        <div class="pay-payslip-list-head">
          <span>{{ isSelfService ? '我的工资条' : '员工工资条' }}</span>
          <span class="pay-muted">{{ payslips.length }} 条</span>
        </div>
        <button
          v-for="item in payslips"
          :key="item.id"
          class="pay-payslip-item"
          :class="{ active: selected && selected.id === item.id }"
          type="button"
          @click="emit('select', item)"
        >
          <span class="pay-payslip-avatar" aria-hidden="true">{{ item.employeeName.charAt(0) }}</span>
          <span class="pay-payslip-main">
            <strong>{{ item.employeeName }}</strong>
            <span class="pay-muted">{{ item.department }} · {{ item.employeeNo }}</span>
          </span>
          <span class="pay-payslip-amount pay-num">{{ amount(item.net) }}</span>
        </button>
      </aside>

      <section v-if="selected" class="pay-payslip-sheet">
        <header class="pay-payslip-sheet-head">
          <div class="pay-payslip-company">
            <span class="pay-sheet-mark" aria-hidden="true">丰</span>
            <div>
              <strong>丰麟云创科技有限公司</strong>
              <p class="pay-muted">FENGLIN CLOUD TECHNOLOGY · 工资条</p>
            </div>
          </div>
          <div class="pay-sheet-meta">
            <StatusBadge :label="statusMeta.label" :tone="statusMeta.tone" />
            <span class="pay-sheet-period">{{ monthLabel(selected.period) }}</span>
          </div>
        </header>

        <div class="pay-sheet-employee">
          <div><span>姓名</span><strong>{{ selected.employeeName }}</strong></div>
          <div><span>工号</span><strong class="pay-num">{{ selected.employeeNo }}</strong></div>
          <div><span>部门</span><strong>{{ selected.department }}</strong></div>
          <div><span>岗位</span><strong>{{ selected.position }}</strong></div>
        </div>

        <div class="pay-sheet-tables">
          <div>
            <h3 class="pay-sheet-section-title">收入项</h3>
            <table class="pay-mini-table">
              <tbody>
                <tr v-for="item in selected.earnings" :key="`e-${item.name}`">
                  <td>{{ item.name }}</td>
                  <td class="pay-cell-amount pay-num">{{ amount(item.amount) }}</td>
                </tr>
              </tbody>
              <tfoot>
                <tr>
                  <td>应发合计</td>
                  <td class="pay-cell-amount pay-num">{{ amount(earningTotal) }}</td>
                </tr>
              </tfoot>
            </table>
          </div>
          <div>
            <h3 class="pay-sheet-section-title">扣款项</h3>
            <table class="pay-mini-table">
              <tbody>
                <tr v-for="item in selected.deductions" :key="`d-${item.name}`">
                  <td>{{ item.name }}</td>
                  <td class="pay-cell-amount pay-num">{{ amount(item.amount) }}</td>
                </tr>
              </tbody>
              <tfoot>
                <tr>
                  <td>扣款合计</td>
                  <td class="pay-cell-amount pay-num">{{ amount(deductionTotal) }}</td>
                </tr>
              </tfoot>
            </table>
          </div>
        </div>

        <div class="pay-sheet-net">
          <div>
            <span>实发工资</span>
            <strong class="pay-num">{{ currency(selected.net) }}</strong>
            <p class="pay-muted">
              应发 {{ amount(selected.gross) }} − 社保公积金
              {{ amount(selected.socialPersonal + selected.fundPersonal) }} − 个税 {{ amount(selected.tax) }}
            </p>
          </div>
          <div class="pay-sheet-bank">
            <span>发放账户</span>
            <strong>{{ selected.bankName }}</strong>
            <p class="pay-num pay-muted">{{ maskAccount(selected.bankAccount) }}</p>
          </div>
        </div>

        <footer class="pay-sheet-foot">
          <p class="pay-muted">
            个税按累计预扣法计算，本期适用税率 {{ selected.rateLabel || '—' }}；
            专项附加扣除累计 {{ amount(selected.specialAdditional) }} 元。
            工资条由系统自动生成，如有疑问请在 {{ dateTime(selected.sentAt) }} 后 5 个工作日内联系薪酬专员。
          </p>
          <div style="display: flex; gap: 8px; flex-wrap: wrap;">
            <button
              v-if="canExport"
              class="pay-btn"
              type="button"
              :disabled="exporting"
              @click="emit('export', selected.employeeId)"
            >
              导出本条
            </button>
            <button class="pay-btn ghost" type="button" @click="emit('select', selected)">刷新</button>
          </div>
        </footer>
      </section>
    </div>
  </template>
</template>
