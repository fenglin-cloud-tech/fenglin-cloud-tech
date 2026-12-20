<script setup>
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import AuditTicketDrawer from './AuditTicketDrawer.vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import {
  AI_PERMISSIONS,
  AUDIT_ACTIONS,
  AUDIT_ACTION_MAP,
  AUDIT_RISK_LEVELS,
  AUDIT_STATUSES,
  AUDIT_STATUS_LABELS,
  RISK_LEVEL_MAP
} from '../../constants'
import { auditActionStates, missingPermissionNotes } from '../../permissions'
import { formatDateTime, formatNumber, formatRelative } from '../../format'

const props = defineProps({
  refreshToken: { type: Number, default: 0 },
  initialTicket: { type: String, default: '' }
})

const { client, permissionSet, showToast } = inject('ai')

const overview = ref(null)
const loading = ref(false)
const error = ref('')
const status = ref('PENDING')
const level = ref('ALL')
const type = ref('')
const keyword = ref('')

const selected = ref([])
const detailId = ref('')
const detail = ref(null)
const detailTrail = ref([])
const detailLoading = ref(false)
const detailError = ref('')
const reviewBusy = ref('')

const batchOpen = ref(false)
const batchAction = ref('APPROVE')
const batchComment = ref('')
const batchBusy = ref(false)

let searchTimer = null

const items = computed(() => overview.value?.items || [])
const summary = computed(() => overview.value?.summary || {})
const types = computed(() => overview.value?.types || [])
const trail = computed(() => overview.value?.trail || [])
const pendingItems = computed(() => items.value.filter(item => item.status === 'PENDING'))
const selectedCount = computed(() => selected.value.length)
const allSelected = computed(() =>
  pendingItems.value.length > 0 && pendingItems.value.every(item => selected.value.includes(item.id)))

const actions = computed(() => auditActionStates({
  permissionSet: permissionSet.value,
  ticket: detail.value,
  selectedCount: selectedCount.value,
  busy: Boolean(reviewBusy.value) || batchBusy.value
}))
const batchActions = computed(() => auditActionStates({
  permissionSet: permissionSet.value,
  selectedCount: selectedCount.value,
  busy: batchBusy.value
}))
const permissionNotes = computed(() =>
  missingPermissionNotes(permissionSet.value, [AI_PERMISSIONS.AUDIT_REVIEW]))

function statusMeta(value) {
  const tones = { PENDING: 'warn', APPROVED: 'ok', RETURNED: 'danger', ESCALATED: 'info' }
  return { label: AUDIT_STATUS_LABELS[value] || value, tone: tones[value] || 'soft' }
}

function levelMeta(value) {
  return RISK_LEVEL_MAP[value] || RISK_LEVEL_MAP.LOW
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    overview.value = await client.value.auditOverview({
      status: status.value,
      level: level.value,
      type: type.value,
      keyword: keyword.value.trim()
    })
    selected.value = selected.value.filter(id => items.value.some(item => item.id === id && item.status === 'PENDING'))
  } catch (e) {
    error.value = e.message || '审单队列加载失败'
  } finally {
    loading.value = false
  }
}

async function openDetail(id) {
  detailId.value = id
  detail.value = null
  detailTrail.value = []
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await client.value.auditTicket(id)
    detailTrail.value = detail.value.trail || []
  } catch (e) {
    detailError.value = e.message || '单据详情加载失败'
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  detailId.value = ''
  detail.value = null
  detailTrail.value = []
  detailError.value = ''
}

function toggleSelect(id) {
  if (selected.value.includes(id)) {
    selected.value = selected.value.filter(item => item !== id)
  } else {
    selected.value = [...selected.value, id]
  }
}

function toggleAll() {
  if (allSelected.value) {
    selected.value = []
  } else {
    selected.value = pendingItems.value.map(item => item.id)
  }
}

function changeStatus(event) {
  status.value = event.target.value
  selected.value = []
  load()
}

function changeLevel(event) {
  level.value = event.target.value
  selected.value = []
  load()
}

function changeType(event) {
  type.value = event.target.value
  selected.value = []
  load()
}

function onKeywordInput(event) {
  keyword.value = event.target.value
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}

function resetFilters() {
  status.value = 'PENDING'
  level.value = 'ALL'
  type.value = ''
  keyword.value = ''
  selected.value = []
  load()
}

function openBatch(action) {
  if (!batchActions.value.batch.allowed) {
    showToast(batchActions.value.batch.reason || '请先勾选待审单据')
    return
  }
  batchAction.value = action
  batchComment.value = ''
  batchOpen.value = true
}

async function submitBatch() {
  if (!selectedCount.value) {
    showToast('请先勾选待审单据')
    return
  }
  batchBusy.value = true
  try {
    const result = await client.value.batchReview({
      ids: [...selected.value],
      action: batchAction.value,
      comment: batchComment.value.trim()
    })
    const processed = result.processed?.length || 0
    const skipped = result.skipped?.length || 0
    const label = AUDIT_ACTION_MAP[batchAction.value]?.label || '处理'
    showToast(`已批量${label} ${processed} 单${skipped ? `，${skipped} 单跳过（已完成复核）` : ''}，审计留痕已归档`)
    batchOpen.value = false
    selected.value = []
    await load()
    if (detailId.value) {
      await openDetail(detailId.value)
    }
  } catch (e) {
    showToast(e.message || '批量处理失败，请稍后重试')
  } finally {
    batchBusy.value = false
  }
}

async function review({ action, comment }) {
  if (!detailId.value) {
    return
  }
  reviewBusy.value = action
  try {
    const result = await client.value.reviewTicket(detailId.value, { action, comment })
    if (result.ticket) {
      detail.value = { ...result.ticket, trail: detailTrail.value }
    }
    if (result.trail?.id) {
      detailTrail.value = [result.trail, ...detailTrail.value]
      if (detail.value) {
        detail.value = { ...detail.value, trail: detailTrail.value }
      }
    }
    showToast(`单据已${AUDIT_ACTION_MAP[action]?.label || '处理'}，审计留痕已记录`)
    selected.value = selected.value.filter(id => id !== detailId.value)
    await load()
  } catch (e) {
    showToast(e.message || '复核失败，请稍后重试')
  } finally {
    reviewBusy.value = ''
  }
}

function refresh() {
  load()
  if (detailId.value) {
    openDetail(detailId.value)
  }
}

watch(() => props.refreshToken, refresh)

onMounted(async () => {
  await load()
  if (props.initialTicket) {
    openDetail(props.initialTicket)
  }
})

onBeforeUnmount(() => clearTimeout(searchTimer))
</script>

<template>
  <div class="ai-module ai-audit">
    <section class="ai-kpi-strip">
      <article class="ai-kpi ai-panel">
        <span class="ai-kpi-label">待审队列</span>
        <strong class="ai-kpi-value">{{ summary.pending }}<em>单</em></strong>
        <span class="ai-kpi-note">合计 ¥{{ formatNumber(summary.pendingAmount / 10000, 1) }} 万</span>
      </article>
      <article class="ai-kpi ai-panel">
        <span class="ai-kpi-label">高风险单据</span>
        <strong class="ai-kpi-value is-down">{{ summary.highRisk }}<em>单</em></strong>
        <span class="ai-kpi-note">合计 ¥{{ formatNumber(summary.highRiskAmount / 10000, 1) }} 万</span>
      </article>
      <article class="ai-kpi ai-panel">
        <span class="ai-kpi-label">平均风险分</span>
        <strong class="ai-kpi-value">{{ summary.avgScore }}</strong>
        <span class="ai-kpi-note">按待审队列计算</span>
      </article>
      <article class="ai-kpi ai-panel">
        <span class="ai-kpi-label">已复核</span>
        <strong class="ai-kpi-value">{{ summary.reviewedToday }}<em>单</em></strong>
        <span class="ai-kpi-note">通过 / 退回 / 转人工合计</span>
      </article>
    </section>

    <PermissionNote
      v-if="permissionNotes.length"
      :notes="permissionNotes"
      title="当前角色仅可查看审单队列"
      description="复核与批量处理已禁用，需要权限点："
    />

    <section class="ai-panel ai-audit-panel">
      <header class="ai-panel-head">
        <div>
          <h2>待审队列</h2>
          <p class="ai-muted">按风险分降序排列，勾选后可批量处理；所有动作写入审计留痕</p>
        </div>
        <button class="ai-btn small" type="button" @click="refresh">刷新</button>
      </header>

      <div class="ai-filter-row">
        <label class="ai-field">
          <span>状态</span>
          <select :value="status" aria-label="按状态筛选" @change="changeStatus">
            <option v-for="item in AUDIT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="ai-field">
          <span>风险</span>
          <select :value="level" aria-label="按风险筛选" @change="changeLevel">
            <option v-for="item in AUDIT_RISK_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="ai-field">
          <span>类型</span>
          <select :value="type" aria-label="按类型筛选" @change="changeType">
            <option value="">全部类型</option>
            <option v-for="item in types" :key="item.value || item" :value="item.value || item">{{ item.label || item }}</option>
          </select>
        </label>
        <label class="ai-search">
          <input
            :value="keyword"
            type="search"
            placeholder="搜索单号、申请人、部门或供应商"
            aria-label="搜索单据"
            @input="onKeywordInput"
          />
        </label>
        <button class="ai-btn small ghost" type="button" @click="resetFilters">重置</button>
      </div>

      <div class="ai-batch-bar">
        <span class="ai-muted">已选 {{ selectedCount }} 单</span>
        <div class="ai-batch-actions">
          <button
            v-for="action in AUDIT_ACTIONS"
            :key="action.value"
            class="ai-btn small"
            :class="action.value === 'APPROVE' ? 'primary' : 'ghost'"
            type="button"
            :data-test="`audit-batch-${action.value.toLowerCase()}`"
            :disabled="!batchActions.batch.allowed"
            :title="batchActions.batch.reason || action.description"
            @click="openBatch(action.value)"
          >
            批量{{ action.label }}
          </button>
        </div>
      </div>

      <StatusState v-if="loading && !overview" state="loading" title="正在加载审单队列与风险评分…" />
      <StatusState
        v-else-if="error && !overview"
        state="error"
        title="审单队列加载失败"
        :description="error"
        @retry="refresh"
      />
      <StatusState
        v-else-if="!items.length"
        state="empty"
        title="当前筛选条件下没有单据"
        description="切换状态或清空筛选后可查看全部待审与已复核单据。"
      >
        <template #action>
          <button class="ai-btn" type="button" @click="resetFilters">重置筛选</button>
        </template>
      </StatusState>
      <template v-else>
        <div v-if="error" class="ai-inline-error" role="alert">
          <span>{{ error }}</span>
          <button class="ai-btn small" type="button" @click="refresh">重试</button>
        </div>
        <div class="ai-table-scroll">
          <table class="ai-table ai-audit-table">
            <thead>
              <tr>
                <th class="ai-col-check">
                  <input
                    type="checkbox"
                    :checked="allSelected"
                    :disabled="!pendingItems.length"
                    aria-label="全选待审单据"
                    @change="toggleAll"
                  />
                </th>
                <th>单据</th>
                <th>申请人 / 部门</th>
                <th>金额</th>
                <th>风险</th>
                <th>命中规则</th>
                <th>提交时间</th>
                <th>状态</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="ticket in items"
                :key="ticket.id"
                :class="{ 'is-selected': selected.includes(ticket.id) }"
              >
                <td class="ai-col-check">
                  <input
                    type="checkbox"
                    :checked="selected.includes(ticket.id)"
                    :disabled="ticket.status !== 'PENDING'"
                    :aria-label="`选择单据 ${ticket.no || ticket.id}`"
                    @change="toggleSelect(ticket.id)"
                  />
                </td>
                <td>
                  <div class="ai-cell-main ai-num">{{ ticket.no || ticket.id }}</div>
                  <div class="ai-cell-sub">{{ ticket.type }} · {{ ticket.vendor }}</div>
                </td>
                <td>
                  <div class="ai-cell-main">{{ ticket.applicant }}</div>
                  <div class="ai-cell-sub">{{ ticket.department }}</div>
                </td>
                <td class="ai-num">¥{{ formatNumber(ticket.amount, 2) }}</td>
                <td>
                  <div class="ai-score">
                    <b class="ai-num" :class="`tone-${levelMeta(ticket.level).tone}`">{{ ticket.riskScore }}</b>
                    <span class="ai-score-bar">
                      <i :class="`tone-${levelMeta(ticket.level).tone}`" :style="{ width: `${ticket.riskScore}%` }"></i>
                    </span>
                  </div>
                  <span class="ai-cell-sub">{{ levelMeta(ticket.level).label }}</span>
                </td>
                <td>
                  <span class="ai-chip">{{ ticket.hitCount === null ? '命中待查' : `${ticket.hitCount} 条` }}</span>
                  <div class="ai-cell-sub">{{ ticket.rules.find(rule => rule.hit)?.name || '—' }}</div>
                </td>
                <td class="ai-num">{{ formatRelative(ticket.submittedAt) }}</td>
                <td>
                  <span class="ai-tag" :class="`tone-${statusMeta(ticket.status).tone}`">
                    {{ statusMeta(ticket.status).label }}
                  </span>
                </td>
                <td class="ai-table-action">
                  <button class="ai-btn small ghost" type="button" data-test="audit-view" @click="openDetail(ticket.id)">
                    查看
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
    </section>

    <section class="ai-panel ai-trail-panel">
      <header class="ai-panel-head">
        <div>
          <h2>审计留痕</h2>
          <p class="ai-muted">最近 10 条复核记录，按时间倒序，不可篡改</p>
        </div>
      </header>
      <ul class="ai-trail-list">
        <li v-for="item in trail" :key="item.id">
          <span class="ai-trail-action" :class="`tone-${AUDIT_ACTION_MAP[item.action]?.tone || 'info'}`">
            {{ item.actionLabel }}
          </span>
          <div>
            <strong>{{ item.actor }}</strong>
            <span class="ai-muted">{{ formatDateTime(item.at) }} · {{ item.ticketId }} · {{ item.ip }}</span>
            <p>{{ item.comment }}</p>
          </div>
        </li>
      </ul>
    </section>

    <AuditTicketDrawer
      v-if="detailId"
      :ticket="detail"
      :loading="detailLoading"
      :error="detailError"
      :actions="actions"
      :busy="Boolean(reviewBusy)"
      :trail="detailTrail"
      @close="closeDetail"
      @retry="openDetail(detailId)"
      @review="review"
    />

    <div v-if="batchOpen" class="ai-modal-backdrop" @click.self="batchOpen = false">
      <div class="ai-modal" role="dialog" aria-label="批量处理单据">
        <header class="ai-modal-head">
          <h2>批量{{ AUDIT_ACTION_MAP[batchAction]?.label }} {{ selectedCount }} 张单据</h2>
          <button class="ai-icon-btn" type="button" aria-label="关闭" @click="batchOpen = false">×</button>
        </header>
        <p class="ai-muted">{{ AUDIT_ACTION_MAP[batchAction]?.description }}。处理结果与意见将写入每张单据的审计留痕。</p>
        <ul class="ai-batch-list">
          <li v-for="id in selected.slice(0, 5)" :key="id" class="ai-num">{{ id }}</li>
          <li v-if="selected.length > 5" class="ai-muted">等 {{ selected.length }} 张单据…</li>
        </ul>
        <label class="ai-field">
          <span>批量意见</span>
          <textarea v-model="batchComment" rows="3" placeholder="将统一写入所选单据的复核意见与审计留痕"></textarea>
        </label>
        <div class="ai-modal-actions">
          <button class="ai-btn ghost" type="button" :disabled="batchBusy" @click="batchOpen = false">取消</button>
          <button class="ai-btn primary" type="button" data-test="audit-batch-confirm" :disabled="batchBusy" @click="submitBatch">
            {{ batchBusy ? '处理中…' : '确认处理' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
