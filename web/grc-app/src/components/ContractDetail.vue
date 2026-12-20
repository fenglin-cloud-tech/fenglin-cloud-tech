<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { ACTION_MAP, CONTRACT_ACTIONS, TIMELINE_TYPE_LABELS } from '../constants'
import { contractActionState, editState as resolveEditState, isExpiring } from '../permissions'
import { currency, dateText, dayText, daysUntil, percent, timelineTime } from '../format'

const props = defineProps({
  contract: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  can: { type: Function, default: () => () => false }
})

const emit = defineEmits(['back', 'retry', 'action', 'edit'])

const actionStates = computed(() => contractActionState(props.contract, { can: props.can }))
const visibleActions = computed(() =>
  CONTRACT_ACTIONS.map(action => ({ ...action, ...(actionStates.value[action.key] || {}) })).filter(
    action => action.visible
  )
)
const edit = computed(() => resolveEditState(props.contract, { can: props.can }))

const clauses = computed(() => props.contract?.clauses || [])
const approvals = computed(() => props.contract?.approvals || [])
const signatures = computed(() => props.contract?.signatures || [])
const milestones = computed(() => props.contract?.milestones || [])
const changes = computed(() => props.contract?.changes || [])
const attachments = computed(() => props.contract?.attachments || [])
const timeline = computed(() => props.contract?.timeline || [])

const days = computed(() => daysUntil(props.contract?.expireDate))
const expiring = computed(() => isExpiring(props.contract))

const statusNote = computed(() => {
  const contract = props.contract
  if (!contract) {
    return ''
  }
  if (contract.status === 'DRAFT') {
    return '合同处于起草阶段，补充相对方、条款与金额后提交审批。'
  }
  if (contract.status === 'PENDING_APPROVAL') {
    const pending = approvals.value.find(item => item.status === 'PENDING')
    return `审批进行中${pending ? `，当前节点：${pending.node} · ${pending.approver}` : ''}。`
  }
  if (contract.status === 'APPROVED') {
    return '审批已通过，等待双方完成电子签章或用印。'
  }
  if (contract.status === 'ACTIVE') {
    return expiring.value
      ? `合同执行中，${dayText(days.value)}到期，请及时安排续签或终止。`
      : `合同正常执行中，${dayText(days.value)}到期。`
  }
  if (contract.status === 'EXPIRED') {
    return `合同已于 ${dateText(contract.expireDate)} 到期，可续签或归档留存。`
  }
  if (contract.status === 'RENEWED') {
    return '合同已完成续签，原合同留档，可继续归档留存。'
  }
  if (contract.status === 'TERMINATED') {
    return `合同已于 ${dateText(contract.terminateDate)} 提前终止：${contract.terminateReason || '双方协商一致'}`
  }
  if (contract.status === 'ARCHIVED') {
    return `合同已于 ${dateText(contract.archivedAt)} 归档，仅可查看与追溯。`
  }
  if (contract.status === 'REJECTED') {
    return '审批已驳回，修订条款后可重新提交审批。'
  }
  return ''
})

function approvalClass(status) {
  if (status === 'APPROVED') {
    return 'is-approved'
  }
  if (status === 'REJECTED') {
    return 'is-rejected'
  }
  return 'is-pending'
}

function milestoneClass(status) {
  if (status === 'DONE') {
    return 'is-done'
  }
  if (status === 'IN_PROGRESS') {
    return 'is-active'
  }
  if (status === 'OVERDUE') {
    return 'is-overdue'
  }
  return ''
}

function timelineClass(type) {
  if (type === 'CHANGE' || type === 'RENEW') {
    return 'is-change'
  }
  if (type === 'TERMINATE' || type === 'REJECT') {
    return 'is-terminate'
  }
  return ''
}

function changeLabel(type) {
  return ACTION_MAP[String(type).toLowerCase()]?.label || TIMELINE_TYPE_LABELS[type] || type
}
</script>

<template>
  <div class="grc-back-line">
    <button class="grc-link" type="button" @click="emit('back')">← 返回合同列表</button>
    <span>/</span>
    <span>{{ contract?.contractNo || '合同详情' }}</span>
  </div>

  <StatusState v-if="loading" state="loading" title="正在加载合同详情…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="合同详情加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <template v-else-if="contract">
    <header class="grc-detail-hero">
      <div style="min-width: 0;">
        <h2>{{ contract.name }}</h2>
        <div class="grc-hero-meta">
          <span class="grc-cell-no">{{ contract.contractNo }}</span>
          <StatusBadge :value="contract.status" />
          <StatusBadge :value="contract.type" kind="type" />
          <span>{{ contract.counterpartyName }}</span>
          <span>·</span>
          <span>负责人 {{ contract.owner }}</span>
          <span>·</span>
          <span>{{ contract.department }}</span>
        </div>
        <div class="grc-inline-note" style="margin-top: 10px;">
          <span aria-hidden="true">◆</span>
          <span>{{ statusNote }}</span>
        </div>
      </div>
      <div class="grc-hero-amount">
        <span>合同金额</span>
        <strong>{{ currency(contract.amount) }}</strong>
        <span v-if="contract.status === 'ACTIVE'">{{ dayText(days) }}</span>
      </div>
    </header>

    <div class="grc-detail-toolbar">
      <button
        v-if="edit.visible"
        class="grc-btn small"
        type="button"
        :disabled="!edit.allowed"
        :title="edit.allowed ? '编辑合同基本信息、条款与金额' : edit.reason"
        @click="emit('edit')"
      >
        编辑合同
      </button>
      <button
        v-for="action in visibleActions"
        :key="action.key"
        class="grc-btn small"
        :class="{ danger: action.key === 'terminate' }"
        type="button"
        :disabled="!action.allowed"
        :title="action.allowed ? action.description : action.reason"
        @click="emit('action', action.key)"
      >
        {{ action.label }}
      </button>
      <span v-if="!visibleActions.length && !edit.visible" class="grc-muted" style="font-size: 11.5px;">
        当前角色仅可查看合同档案
      </span>
      <span class="grc-toolbar-note">合同正文、附件与签章文件由文件服务承载，本期展示元数据</span>
    </div>

    <div class="grc-detail-grid">
      <section class="grc-card">
        <header class="grc-card-head">
          <h2>基本信息</h2>
          <span class="grc-head-note">合同主数据</span>
        </header>
        <div class="grc-card-body">
          <dl class="grc-kv">
            <div class="grc-kv-item">
              <dt class="grc-kv-label">合同编号</dt>
              <dd class="grc-kv-value grc-cell-no">{{ contract.contractNo }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">合同类型</dt>
              <dd class="grc-kv-value">{{ contract.typeLabel }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">相对方</dt>
              <dd class="grc-kv-value">{{ contract.counterpartyName || '—' }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">合同金额</dt>
              <dd class="grc-kv-value amount">{{ currency(contract.amount) }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">负责人</dt>
              <dd class="grc-kv-value">{{ contract.owner }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">所属部门</dt>
              <dd class="grc-kv-value">{{ contract.department || '—' }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">签署日期</dt>
              <dd class="grc-kv-value">{{ dateText(contract.signDate) }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">生效日期</dt>
              <dd class="grc-kv-value">{{ dateText(contract.effectiveDate) }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">到期日期</dt>
              <dd class="grc-kv-value">{{ dateText(contract.expireDate) }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">自动续签</dt>
              <dd class="grc-kv-value">{{ contract.autoRenew ? '开启' : '关闭' }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">合同模板</dt>
              <dd class="grc-kv-value">{{ contract.templateName || '自拟合同' }}</dd>
            </div>
            <div class="grc-kv-item">
              <dt class="grc-kv-label">最近更新</dt>
              <dd class="grc-kv-value">{{ timelineTime(contract.updatedAt) }}</dd>
            </div>
          </dl>
          <p v-if="contract.remark" style="margin-top: 12px; font-size: 12px; color: #6a7c86;">
            备注：{{ contract.remark }}
          </p>
        </div>
      </section>

      <section class="grc-card">
        <header class="grc-card-head">
          <h2>合同条款</h2>
          <span class="grc-head-note">{{ clauses.length }} 条 · 含风险标记</span>
        </header>
        <div class="grc-card-body">
          <div v-if="!clauses.length" class="grc-muted">暂无合同条款</div>
          <div v-else class="grc-clause-list">
            <article v-for="item in clauses" :key="item.id" class="grc-clause">
              <div class="grc-clause-head">
                <strong>{{ item.title }}</strong>
                <span style="display: inline-flex; align-items: center; gap: 6px;">
                  <span class="grc-clause-code">{{ item.code }}</span>
                  <span class="grc-risk" :class="String(item.risk).toLowerCase()">{{ item.riskLabel }}</span>
                </span>
              </div>
              <p class="grc-clause-body">{{ item.content }}</p>
            </article>
          </div>
        </div>
      </section>
    </div>

    <div class="grc-detail-grid">
      <section class="grc-card">
        <header class="grc-card-head">
          <h2>审批记录</h2>
          <span class="grc-head-note">{{ approvals.length }} 个节点</span>
        </header>
        <div class="grc-card-body">
          <div v-if="!approvals.length" class="grc-muted">尚未提交审批</div>
          <div v-else class="grc-approval-flow">
            <div
              v-for="item in approvals"
              :key="item.id"
              class="grc-approval-node"
              :class="approvalClass(item.status)"
            >
              <span class="grc-approval-dot" aria-hidden="true">
                {{ item.status === 'APPROVED' ? '✓' : item.status === 'REJECTED' ? '×' : '·' }}
              </span>
              <div>
                <div class="grc-approval-title">
                  <strong>{{ item.node }}</strong>
                  <time>{{ item.at ? timelineTime(item.at) : '待处理' }}</time>
                </div>
                <p class="grc-approval-detail">
                  {{ item.approver }}
                  <template v-if="item.comment"> · {{ item.comment }}</template>
                </p>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section class="grc-card">
        <header class="grc-card-head">
          <h2>签署记录</h2>
          <span class="grc-head-note">电子签章 / 纸质用印</span>
        </header>
        <div class="grc-card-body">
          <div v-if="!signatures.length" class="grc-muted">合同尚未进入签署环节</div>
          <div v-else class="grc-sign-grid">
            <div
              v-for="item in signatures"
              :key="item.id"
              class="grc-sign-card"
              :class="item.status === 'SIGNED' ? 'is-signed' : 'is-pending'"
            >
              <div class="grc-sign-party">{{ item.party }}</div>
              <div class="grc-sign-meta">
                <div>签署人：{{ item.signer || '—' }}</div>
                <div>方式：{{ item.method === 'ESIGN' ? '电子签章' : '纸质用印' }}</div>
                <div>{{ item.status === 'SIGNED' ? `签署时间：${timelineTime(item.signedAt)}` : '等待签署' }}</div>
              </div>
            </div>
          </div>
          <div class="grc-inline-note" style="margin-top: 12px;">
            <span aria-hidden="true">◆</span>
            <span>签署文件哈希与签章证书由电子签平台回传，合同归档时一并留存。</span>
          </div>
        </div>
      </section>
    </div>

    <section class="grc-card" style="margin-bottom: 14px;">
      <header class="grc-card-head">
        <h2>履约里程碑</h2>
        <span class="grc-head-note">计划与实际对比 · {{ milestones.length }} 个节点</span>
      </header>
      <div class="grc-card-body">
        <div v-if="!milestones.length" class="grc-muted">暂无履约里程碑</div>
        <div v-else class="grc-milestone-list">
          <div
            v-for="item in milestones"
            :key="item.id"
            class="grc-milestone"
            :class="milestoneClass(item.status)"
          >
            <span class="grc-milestone-dot" aria-hidden="true">{{ item.status === 'DONE' ? '✓' : '·' }}</span>
            <div>
              <div class="grc-milestone-name">{{ item.name }}</div>
              <span class="grc-milestone-sub">{{ item.owner || '—' }}<template v-if="item.remark"> · {{ item.remark }}</template></span>
            </div>
            <span class="grc-milestone-date">计划 {{ dateText(item.plannedDate) }}</span>
            <span class="grc-milestone-date">
              {{ item.actualDate ? `实际 ${dateText(item.actualDate)}` : '待完成' }}
            </span>
          </div>
        </div>
        <div class="grc-summary-line" style="padding: 10px 0 0;">
          <span>履约完成度
            <strong>{{ percent(milestones.filter(item => item.status === 'DONE').length / Math.max(1, milestones.length)) }}</strong>
          </span>
          <span>到期日 <strong>{{ dateText(contract.expireDate) }}</strong></span>
        </div>
      </div>
    </section>

    <div class="grc-detail-grid">
      <section class="grc-card">
        <header class="grc-card-head">
          <h2>变更 / 续签 / 终止</h2>
          <span class="grc-head-note">{{ changes.length }} 条记录</span>
        </header>
        <div class="grc-card-body">
          <div v-if="!changes.length" class="grc-muted">暂无变更、续签或终止记录</div>
          <div v-else class="grc-timeline">
            <div v-for="item in changes" :key="item.id" class="grc-timeline-item">
              <div class="grc-timeline-title">
                <span>
                  <span class="grc-timeline-type">{{ changeLabel(item.type) }}</span>
                  {{ item.summary }}
                </span>
                <time>{{ timelineTime(item.at) }}</time>
              </div>
              <p class="grc-timeline-detail">
                {{ item.operator }}
                <template v-if="item.oldAmount !== item.newAmount">
                  · 金额 {{ currency(item.oldAmount) }} → {{ currency(item.newAmount) }}
                </template>
                <template v-if="item.oldExpireDate && item.newExpireDate">
                  · 到期 {{ dateText(item.oldExpireDate) }} → {{ dateText(item.newExpireDate) }}
                </template>
              </p>
            </div>
          </div>
        </div>
      </section>

      <section class="grc-card">
        <header class="grc-card-head">
          <h2>附件</h2>
          <span class="grc-head-note">{{ attachments.length }} 份 · 占位元数据</span>
        </header>
        <div class="grc-card-body">
          <div v-if="!attachments.length" class="grc-muted">暂无附件</div>
          <div v-else class="grc-attach-list">
            <div v-for="item in attachments" :key="item.id" class="grc-attach">
              <span class="grc-attach-icon">{{ item.type || 'FILE' }}</span>
              <span class="grc-attach-name" :title="item.name">{{ item.name }}</span>
              <span class="grc-attach-size">{{ item.size }}</span>
            </div>
          </div>
          <div class="grc-inline-note" style="margin-top: 12px;">
            <span aria-hidden="true">◆</span>
            <span>附件上传、下载与版本管理由文件服务承载，本期保留占位与元数据展示。</span>
          </div>
        </div>
      </section>
    </div>

    <section class="grc-card">
      <header class="grc-card-head">
        <h2>全生命周期时间线</h2>
        <span class="grc-head-note">{{ timeline.length }} 条记录</span>
      </header>
      <div class="grc-card-body">
        <div v-if="!timeline.length" class="grc-muted">暂无时间线记录</div>
        <div v-else class="grc-timeline">
          <div
            v-for="item in timeline"
            :key="item.id"
            class="grc-timeline-item"
            :class="timelineClass(item.type)"
          >
            <div class="grc-timeline-title">
              <span>
                <span class="grc-timeline-type">{{ TIMELINE_TYPE_LABELS[item.type] || item.type }}</span>
                {{ item.title }}
              </span>
              <time>{{ timelineTime(item.at) }}</time>
            </div>
            <p class="grc-timeline-detail">
              {{ item.operator }}<template v-if="item.detail"> · {{ item.detail }}</template>
            </p>
          </div>
        </div>
      </div>
    </section>
  </template>
  <StatusState v-else state="empty" title="未找到该合同" description="合同可能已被删除或不属于当前租户。" />
</template>
