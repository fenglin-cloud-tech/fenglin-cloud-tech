<script setup>
import { computed, ref } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { PAYROLL_STATUS_MAP, WIZARD_STEPS } from '../constants'
import { amount, currency, monthLabel } from '../format'

const props = defineProps({
  periods: { type: Array, default: () => [] },
  period: { type: String, default: '' },
  run: { type: Object, default: null },
  rows: { type: Array, default: () => [] },
  checks: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actionLoading: { type: Boolean, default: false },
  actionError: { type: String, default: '' },
  actionNotice: { type: String, default: '' },
  canRun: { type: Boolean, default: false },
  canApprove: { type: Boolean, default: false },
  approverName: { type: String, default: '' }
})

const emit = defineEmits(['retry', 'period-change', 'action'])

const comment = ref('')
const confirmLock = ref(false)

const status = computed(() => props.run?.status || 'DRAFT')
const statusMeta = computed(() => PAYROLL_STATUS_MAP[status.value] || PAYROLL_STATUS_MAP.DRAFT)
const periodMeta = computed(() => props.periods.find(item => item.period === props.period) || null)
const locked = computed(() => status.value === 'LOCKED')
const hasRows = computed(() => props.rows.length > 0)

// 与后端状态机一致：DRAFT（试算前/试算后）→ PENDING_APPROVAL → APPROVED → LOCKED
const stepIndex = computed(() => {
  switch (status.value) {
    case 'DRAFT':
      return hasRows.value ? 3 : 2
    case 'PENDING_APPROVAL':
      return 4
    case 'APPROVED':
      return 5
    case 'LOCKED':
      return 6
    default:
      return 2
  }
})

const stepState = computed(() => index => {
  if (locked.value) {
    return 'done'
  }
  if (index < stepIndex.value) {
    return 'done'
  }
  return index === stepIndex.value ? 'active' : 'todo'
})

const previewRows = computed(() => props.rows.slice(0, 5))
const warningChecks = computed(() => props.checks.filter(item => item.status !== 'ok'))

const primaryAction = computed(() => {
  switch (status.value) {
    case 'DRAFT':
      return hasRows.value
        ? { key: 'submit', label: '提交审批', permission: props.canRun }
        : { key: 'calculate', label: '执行薪酬试算', permission: props.canRun }
    case 'PENDING_APPROVAL':
      return { key: 'approve', label: '审批通过', permission: props.canApprove }
    case 'APPROVED':
      return { key: 'lock', label: '锁定本期薪酬', permission: props.canApprove }
    default:
      return { key: '', label: '本期已锁定', permission: false }
  }
})

const canAct = computed(() => Boolean(primaryAction.value.key) && primaryAction.value.permission && !props.actionLoading)

function act() {
  const action = primaryAction.value.key
  if (!action) {
    return
  }
  if (action === 'lock' && !confirmLock.value) {
    confirmLock.value = true
    return
  }
  emit('action', action, {
    comment: comment.value,
    approver: props.approverName
  })
}

function resetConfirm() {
  confirmLock.value = false
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在加载算薪批次…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="算薪向导加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else>
    <section class="pay-wizard-head">
      <div>
        <span class="pay-kicker">PAYROLL RUN</span>
        <h2>{{ monthLabel(period) }} 薪酬核算</h2>
        <p class="pay-muted">
          逐步骤完成期间选择、数据校验、试算、审批与锁定；锁定后工资表、工资条与银行代发文件同步生成。
        </p>
      </div>
      <div class="pay-wizard-head-right">
        <StatusBadge :label="statusMeta.label" :tone="statusMeta.tone" />
        <label class="pay-field" style="gap: 0;">
          <select
            class="pay-select"
            :value="period"
            aria-label="选择计薪期间"
            :disabled="actionLoading"
            @change="emit('period-change', $event.target.value)"
          >
            <option v-for="item in periods" :key="item.period" :value="item.period">
              {{ item.label }} · {{ item.status === 'LOCKED' ? '已锁定' : '开放' }}
            </option>
          </select>
        </label>
      </div>
    </section>

    <ol class="pay-steps">
      <li v-for="(step, index) in WIZARD_STEPS" :key="step.key" class="pay-step" :class="stepState(index + 1)">
        <span class="pay-step-index">{{ stepState(index + 1) === 'done' ? '✓' : index + 1 }}</span>
        <div>
          <strong>{{ step.label }}</strong>
          <p class="pay-muted">{{ step.description }}</p>
        </div>
      </li>
    </ol>

    <div v-if="!run" class="pay-card">
      <div class="pay-card-body">
        <p class="pay-muted">{{ monthLabel(period) }} 还没有算薪批次。</p>
        <button class="pay-btn primary" type="button" style="margin-top: 10px;" @click="emit('action', 'create')">
          创建算薪批次
        </button>
      </div>
    </div>

    <div v-else class="pay-wizard-layout">
      <div class="pay-wizard-main">
        <section class="pay-card">
          <header class="pay-card-head">
            <h2>批次概览</h2>
            <span class="pay-head-note">{{ periodMeta?.attendanceClosed ? '考勤已月结' : '考勤未月结' }} · 发薪日 {{ periodMeta?.payDate || '—' }}</span>
          </header>
          <div class="pay-card-body">
            <div class="pay-preview-summary">
              <div class="pay-preview-cell">
                <span>计薪人数</span>
                <strong>{{ run.headcount }} 人</strong>
              </div>
              <div class="pay-preview-cell">
                <span>应发合计</span>
                <strong>{{ currency(run.gross) }}</strong>
              </div>
              <div class="pay-preview-cell">
                <span>实发合计</span>
                <strong>{{ currency(run.net) }}</strong>
              </div>
              <div class="pay-preview-cell">
                <span>个人所得税</span>
                <strong>{{ currency(run.tax) }}</strong>
              </div>
            </div>

            <div v-if="status === 'PENDING_APPROVAL'" class="pay-approval-box">
              <div>
                <strong>提交审批</strong>
                <p class="pay-muted">请确认试算差异与专项扣除后审批，审批通过后才可锁定本期。</p>
              </div>
              <label class="pay-field" style="min-width: 240px; flex: 1;">
                <span class="pay-field-label">审批意见</span>
                <input v-model="comment" class="pay-input" type="text" placeholder="如：同意发放，差异已核对" />
              </label>
            </div>
            <div v-else-if="status === 'DRAFT' && hasRows" class="pay-inline-note" style="margin-top: 4px;">
              试算已完成。{{ warningChecks.length }} 项提示需确认，确认无误后提交薪酬负责人审批。
            </div>
            <div v-else-if="locked" class="pay-lock-note">
              本期薪酬已于 {{ run.lockedAt }} 锁定，工资表与工资条不可再修改；如需调整须由薪酬经理发起反锁定。
            </div>

            <p v-if="actionError" class="pay-dialog-error" style="margin-top: 12px;">{{ actionError }}</p>
            <p v-if="actionNotice" class="pay-inline-note" style="margin-top: 12px;">{{ actionNotice }}</p>

            <div class="pay-wizard-actions">
              <template v-if="confirmLock">
                <span class="pay-danger-text" style="font-size: 12px;">锁定后不可撤销，确认锁定 {{ monthLabel(period) }}？</span>
                <button class="pay-btn danger" type="button" :disabled="actionLoading" @click="act">
                  {{ actionLoading ? '处理中…' : '确认锁定' }}
                </button>
                <button class="pay-btn" type="button" @click="resetConfirm">取消</button>
              </template>
              <template v-else>
                <button class="pay-btn primary" type="button" :disabled="!canAct" @click="act">
                  {{ actionLoading ? '处理中…' : primaryAction.label }}
                </button>
                <button
                  v-if="status === 'DRAFT' && hasRows && canRun"
                  class="pay-btn"
                  type="button"
                  :disabled="actionLoading"
                  @click="emit('action', 'calculate')"
                >
                  重新试算
                </button>
                <span v-if="!primaryAction.permission && !locked" class="pay-muted" style="font-size: 11.5px;">
                  当前角色无此步骤操作权限
                </span>
              </template>
            </div>
          </div>
        </section>

        <section class="pay-card">
          <header class="pay-card-head">
            <h2>试算预览</h2>
            <span class="pay-head-note">前 5 名员工 · 共 {{ rows.length }} 人</span>
          </header>
          <div class="pay-table-wrap" style="border: 0;">
            <table class="pay-table">
              <thead>
                <tr>
                  <th>员工</th>
                  <th>部门</th>
                  <th class="pay-cell-amount">应发</th>
                  <th class="pay-cell-amount">社保公积金</th>
                  <th class="pay-cell-amount">个税</th>
                  <th class="pay-cell-amount">实发</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in previewRows" :key="row.id">
                  <td>
                    <div class="pay-cell-main">
                      <strong>{{ row.name }}</strong>
                      <span class="pay-cell-sub pay-num">{{ row.employeeNo }}</span>
                    </div>
                  </td>
                  <td>{{ row.department }}</td>
                  <td class="pay-cell-amount pay-num">{{ amount(row.gross) }}</td>
                  <td class="pay-cell-amount pay-num">{{ amount(row.socialPersonal + row.fundPersonal) }}</td>
                  <td class="pay-cell-amount pay-num">{{ amount(row.tax) }}</td>
                  <td class="pay-cell-amount pay-num pay-amount-strong">{{ amount(row.net) }}</td>
                </tr>
                <tr v-if="!previewRows.length">
                  <td colspan="6" class="pay-muted" style="text-align: center; padding: 22px;">
                    尚未试算，完成数据校验后执行试算即可预览。
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>

      <aside class="pay-wizard-side">
        <section class="pay-card">
          <header class="pay-card-head">
            <h2>数据校验</h2>
            <span class="pay-head-note">{{ checks.filter(item => item.status !== 'ok').length }} 项提示</span>
          </header>
          <div class="pay-card-body">
            <ol v-if="checks.length" class="pay-check-list">
              <li v-for="check in checks" :key="check.key" class="pay-check-item">
                <span class="pay-check-dot" :class="check.status === 'ok' ? 'ok' : check.status === 'error' ? 'danger' : 'warn'">
                  {{ check.status === 'ok' ? '✓' : check.status === 'error' ? '!' : '△' }}
                </span>
                <div>
                  <strong>{{ check.label }}</strong>
                  <p class="pay-muted">{{ check.detail }}</p>
                </div>
              </li>
            </ol>
            <p v-else class="pay-muted">数据校验提示随薪资档案与试算结果实时生成。</p>
          </div>
        </section>

        <section class="pay-card">
          <header class="pay-card-head">
            <h2>批次信息</h2>
          </header>
          <div class="pay-card-body">
            <dl class="pay-kv single">
              <div><dt>批次编号</dt><dd class="pay-num">{{ run.id }}</dd></div>
              <div><dt>制单</dt><dd>{{ run.operator || '—' }}</dd></div>
              <div><dt>试算时间</dt><dd>{{ run.calculatedAt || '—' }}</dd></div>
              <div><dt>审批人</dt><dd>{{ run.approver || '待审批' }}</dd></div>
              <div><dt>锁定时间</dt><dd>{{ run.lockedAt || '—' }}</dd></div>
            </dl>
          </div>
        </section>
      </aside>
    </div>
  </template>
</template>
