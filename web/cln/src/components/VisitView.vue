<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import {
  CLN_PERMISSIONS,
  ticketActionState,
  visitFinishBlockers
} from '../permissions'
import {
  TRIAGE_LEVELS,
  VISIT_STATUSES,
  TICKET_STATUSES
} from '../constants'
import { dateTimeText, today, weekdayText } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  can: { type: Function, required: true },
  org: { type: Object, required: true },
  focus: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['navigate', 'notify', 'refresh-org'])

const view = ref('queue')
const departmentId = ref('')
const queueDate = ref(today())

const queue = reactive({
  data: null,
  loading: false,
  error: '',
  pendingTicketId: '',
  autoRefresh: true
})

const visits = reactive({
  items: [],
  loading: false,
  error: '',
  status: 'ALL',
  lookupId: '',
  realModeHint: ''
})

const detail = reactive({
  open: false,
  visitId: '',
  visit: null,
  orders: [],
  documents: [],
  loading: false,
  error: '',
  finishOpen: false,
  finishError: '',
  finishing: false,
  finishForm: { diagnosisSummary: '', needFollowUp: false, followUpDays: '' }
})

const triage = reactive({
  open: false,
  ticket: null,
  visit: null,
  loading: false,
  error: '',
  form: {
    triageLevel: 'LEVEL_4',
    temperature: '',
    pulse: '',
    respiration: '',
    systolic: '',
    diastolic: '',
    height: '',
    weight: '',
    painScore: '',
    overrideReason: '',
    note: ''
  }
})

const transfer = reactive({
  open: false,
  visit: null,
  toDepartmentId: '',
  toDoctorId: '',
  reason: '',
  submitting: false,
  error: ''
})

const departmentOptions = computed(() => props.org.departments || [])

const blockers = computed(() =>
  visitFinishBlockers({
    orders: detail.orders,
    emrDocuments: detail.documents,
    chargeId: detail.visit?.chargeId || ''
  })
)

const finishActionVisible = computed(() => props.can(CLN_PERMISSIONS.VISIT_FINISH))

let timer = null

async function loadQueue() {
  if (!departmentId.value) {
    queue.data = null
    queue.error = departmentOptions.value.length ? '' : '暂无科室上下文，请先在号源中维护科室'
    return
  }
  queue.loading = true
  queue.error = ''
  try {
    queue.data = await props.client.getQueues({
      departmentId: departmentId.value,
      queueDate: queueDate.value
    })
  } catch (error) {
    queue.data = null
    queue.error = error.message || '队列加载失败'
  } finally {
    queue.loading = false
  }
}

async function ticketAction(ticket, action) {
  if (queue.pendingTicketId) {
    return
  }
  queue.pendingTicketId = ticket.ticketId
  try {
    if (action === 'call') {
      await props.client.callQueueTicket(ticket.ticketId)
      emit('notify', `已叫号 ${ticket.queueNo} ${ticket.patientName || ''}`)
    } else if (action === 'skip') {
      const reason = typeof window !== 'undefined' ? window.prompt('过号原因', '患者未到场') : ''
      if (reason === null) {
        return
      }
      await props.client.skipQueueTicket(ticket.ticketId, { reason: reason || '过号' })
      emit('notify', `已过号 ${ticket.queueNo}`)
    } else {
      await props.client.completeQueueTicket(ticket.ticketId)
      emit('notify', `已完成 ${ticket.queueNo}`)
    }
    await loadQueue()
  } catch (error) {
    emit('notify', error.message || '队列操作失败')
  } finally {
    queue.pendingTicketId = ''
  }
}

async function startVisit(ticket) {
  try {
    const visit = await props.client.getVisit(ticket.visitId)
    const started = await props.client.startVisit({
      registrationId: visit.registrationId,
      doctorId: visit.doctorId
    })
    emit('notify', `已接诊：${started.visitNo}`)
    await loadQueue()
    openVisit(started.visitId)
  } catch (error) {
    emit('notify', error.message || '接诊失败')
  }
}

async function openVisit(visitId) {
  detail.open = true
  detail.visitId = visitId
  detail.loading = true
  detail.error = ''
  detail.finishOpen = false
  detail.finishError = ''
  try {
    detail.visit = await props.client.getVisit(visitId)
    if (props.client.mock) {
      const [orders, documents] = await Promise.all([
        props.client.supplement.visitOrders(visitId),
        props.client.supplement.visitEmrDocuments(visitId)
      ])
      detail.orders = orders
      detail.documents = documents
    } else {
      detail.orders = []
      detail.documents = []
    }
  } catch (error) {
    detail.error = error.message || '就诊详情加载失败'
  } finally {
    detail.loading = false
  }
}

function openFinish() {
  detail.finishOpen = true
  detail.finishForm = {
    diagnosisSummary: detail.documents[0]?.diagnosis?.[0]?.icdName || '',
    needFollowUp: false,
    followUpDays: ''
  }
  detail.finishError = ''
}

async function submitFinish() {
  detail.finishing = true
  detail.finishError = ''
  try {
    const result = await props.client.finishVisit(detail.visitId, detail.finishForm)
    emit('notify', `就诊已结束，费用单 ${result.charge.chargeId || '待生成'}`)
    detail.finishOpen = false
    detail.open = false
    await loadQueue()
    await loadVisits()
    if (result.charge.chargeId) {
      emit('navigate', 'charge', { chargeId: result.charge.chargeId })
    }
  } catch (error) {
    detail.finishError = error.message || '结束就诊失败'
  } finally {
    detail.finishing = false
  }
}

function openTriage(ticket) {
  triage.open = true
  triage.ticket = ticket
  triage.visit = null
  triage.error = ''
  triage.form = {
    triageLevel: 'LEVEL_4',
    temperature: '',
    pulse: '',
    respiration: '',
    systolic: '',
    diastolic: '',
    height: '',
    weight: '',
    painScore: '',
    overrideReason: '',
    note: ''
  }
}

async function submitTriage() {
  if (!triage.ticket) {
    return
  }
  triage.loading = true
  triage.error = ''
  try {
    await props.client.recordTriage(triage.ticket.visitId, triage.form)
    emit('notify', '分诊记录已保存')
    triage.open = false
    await loadQueue()
  } catch (error) {
    triage.error = error.message || '分诊记录保存失败'
  } finally {
    triage.loading = false
  }
}

function openTransfer() {
  transfer.open = true
  transfer.visit = detail.visit
  transfer.toDepartmentId = ''
  transfer.toDoctorId = ''
  transfer.reason = ''
  transfer.error = ''
}

async function submitTransfer() {
  if (!transfer.toDepartmentId || !transfer.reason.trim()) {
    transfer.error = '目标科室与转诊原因必填'
    return
  }
  transfer.submitting = true
  transfer.error = ''
  try {
    await props.client.transferVisit(detail.visitId, {
      toDepartmentId: transfer.toDepartmentId,
      toDoctorId: transfer.toDoctorId,
      reason: transfer.reason
    })
    emit('notify', '转诊完成')
    transfer.open = false
    detail.open = false
    await loadQueue()
    await loadVisits()
  } catch (error) {
    transfer.error = error.message || '转诊失败'
  } finally {
    transfer.submitting = false
  }
}

async function loadVisits() {
  visits.loading = true
  visits.error = ''
  visits.realModeHint = ''
  try {
    if (props.client.mock) {
      const page = await props.client.supplement.listVisits({
        departmentId: departmentId.value,
        visitDate: queueDate.value,
        status: visits.status === 'ALL' ? '' : visits.status,
        size: 100
      })
      visits.items = page.items
    } else {
      visits.items = []
      visits.realModeHint =
        '就诊列表不在 OpenAPI 契约内：真实模式可从队列进入或按就诊标识精确查询。'
    }
  } catch (error) {
    visits.error = error.message || '就诊列表加载失败'
  } finally {
    visits.loading = false
  }
}

async function lookupVisit() {
  if (!visits.lookupId.trim()) {
    visits.error = '请输入就诊标识'
    return
  }
  visits.loading = true
  visits.error = ''
  try {
    const visit = await props.client.getVisit(visits.lookupId.trim())
    visits.items = [visit]
  } catch (error) {
    visits.items = []
    visits.error = error.message || '就诊查询失败'
  } finally {
    visits.loading = false
  }
}

function goEmr(visitId) {
  emit('navigate', 'emr', { visitId })
}

watch(view, key => {
  if (key === 'queue') {
    loadQueue()
  }
  if (key === 'visits') {
    loadVisits()
  }
})

watch(departmentId, () => {
  loadQueue()
  if (view.value === 'visits') {
    loadVisits()
  }
})

watch(
  () => props.focus,
  focus => {
    if (focus?.tab === 'visit' && focus.visitId) {
      openVisit(focus.visitId)
    }
  },
  { deep: true }
)

onMounted(() => {
  departmentId.value = departmentOptions.value[0]?.id || ''
  loadQueue()
  if (props.focus?.visitId) {
    openVisit(props.focus.visitId)
  }
  timer = setInterval(() => {
    if (queue.autoRefresh && view.value === 'queue' && !queue.loading) {
      loadQueue()
    }
  }, 30000)
})

onBeforeUnmount(() => {
  clearInterval(timer)
})
</script>

<template>
  <section class="cln-view">
    <div class="cln-subnav">
      <button type="button" :class="{ active: view === 'queue' }" @click="view = 'queue'">队列看板</button>
      <button type="button" :class="{ active: view === 'visits' }" @click="view = 'visits'">就诊列表</button>
    </div>

    <article class="cln-card">
      <header class="cln-card-head">
        <div>
          <h3>{{ view === 'queue' ? '候诊与叫号' : '就诊记录' }}</h3>
          <p class="cln-muted">{{ queueDate }} {{ weekdayText(queueDate) }} · 科室与排队数据实时来自队列接口。</p>
        </div>
        <div class="cln-inline">
          <label class="cln-field" style="min-width: 150px;">
            <span>科室</span>
            <select v-model="departmentId" aria-label="队列科室">
              <option value="">请选择科室</option>
              <option v-for="item in departmentOptions" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="cln-field" style="min-width: 140px;">
            <span>日期</span>
            <input v-model="queueDate" type="date" @change="loadQueue(); if (view === 'visits') loadVisits()" />
          </label>
          <button class="cln-btn small" type="button" @click="loadQueue(); loadVisits()">刷新</button>
          <label class="cln-check">
            <input v-model="queue.autoRefresh" type="checkbox" />
            30 秒自动刷新
          </label>
        </div>
      </header>

      <div v-if="queue.error" class="cln-alert danger">{{ queue.error }}</div>
      <div v-if="queue.loading && !queue.data" class="cln-empty">队列加载中…</div>
      <div v-else-if="!queue.data" class="cln-empty">
        请选择科室查看队列。科室列表来自号源数据，如为空请先维护号源。
      </div>
      <template v-else>
        <div class="cln-queue-head">
          <span>当前叫号</span>
          <strong v-if="queue.data.currentCalled.length">
            {{ queue.data.currentCalled.map(item => item.queueNo).join(' / ') }}
          </strong>
          <strong v-else>—</strong>
          <span class="cln-muted">预计等待 {{ queue.data.estimatedWaitMinutes }} 分钟</span>
        </div>

        <div v-if="!queue.data.currentCalled.length" class="cln-empty">暂无正在叫号的患者。</div>
        <div v-else class="cln-called-cards">
          <article v-for="ticket in queue.data.currentCalled" :key="ticket.ticketId" class="cln-called-card">
            <div class="cln-called-number">{{ ticket.queueNo }}</div>
            <div>
              <strong>{{ ticket.patientName || ticket.visitNo }}</strong>
              <p class="cln-muted">{{ ticket.doctorName }} · 叫号 {{ ticket.callCount }} 次 · {{ ticket.calledAt ? dateTimeText(ticket.calledAt) : '—' }}</p>
            </div>
            <StatusBadge :value="ticket.status" kind="TICKET_STATUSES" />
            <div v-if="props.can('cln:visit:start')" class="cln-inline">
              <button class="cln-btn tiny primary" type="button" @click="startVisit(ticket)">
                接诊
              </button>
            </div>
          </article>
        </div>

        <h4 class="cln-sub-title">候诊队列</h4>
        <div v-if="!queue.data.waiting.length" class="cln-empty">当前没有候诊患者。</div>
        <div v-else class="cln-waiting-grid">
          <article v-for="ticket in queue.data.waiting" :key="ticket.ticketId" class="cln-ticket">
            <div class="cln-ticket-no">{{ ticket.queueNo }}</div>
            <div class="cln-ticket-body">
              <strong>{{ ticket.patientName || ticket.visitNo }}</strong>
              <p class="cln-muted">
                {{ ticket.patientNo }} · {{ ticket.doctorName }} · 优先级 {{ ticket.priority }}
              </p>
            </div>
            <div class="cln-inline">
              <button
                v-if="ticketActionState(ticket, { can: props.can }).call.visible"
                class="cln-btn tiny primary"
                type="button"
                :disabled="queue.pendingTicketId === ticket.ticketId"
                @click="ticketAction(ticket, 'call')"
              >
                叫号
              </button>
              <button
                v-if="ticketActionState(ticket, { can: props.can }).skip.visible"
                class="cln-btn tiny"
                type="button"
                :disabled="queue.pendingTicketId === ticket.ticketId"
                @click="ticketAction(ticket, 'skip')"
              >
                过号
              </button>
              <button
                v-if="ticketActionState(ticket, { can: props.can }).complete.visible"
                class="cln-btn tiny"
                type="button"
                @click="ticketAction(ticket, 'complete')"
              >
                完成
              </button>
              <button
                v-if="props.can('cln:visit:triage')"
                class="cln-btn tiny"
                type="button"
                @click="openTriage(ticket)"
              >
                分诊
              </button>
              <button
                v-if="props.can('cln:visit:start')"
                class="cln-btn tiny"
                type="button"
                @click="startVisit(ticket)"
              >
                接诊
              </button>
            </div>
          </article>
        </div>
      </template>
    </article>

    <article v-if="view === 'visits'" class="cln-card">
      <header class="cln-card-head">
        <div>
          <h3>就诊列表</h3>
          <p class="cln-muted">按科室与日期筛选；结束就诊前会校验医嘱与病历状态。</p>
        </div>
        <div class="cln-inline">
          <select v-model="visits.status" class="cln-input-inline" @change="loadVisits">
            <option value="ALL">全部状态</option>
            <option v-for="item in VISIT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
          <input v-model="visits.lookupId" class="cln-input-inline" type="text" placeholder="就诊标识" />
          <button class="cln-btn small" type="button" @click="lookupVisit">精确查询</button>
        </div>
      </header>
      <div v-if="visits.realModeHint" class="cln-alert info">{{ visits.realModeHint }}</div>
      <div v-if="visits.error" class="cln-alert danger">{{ visits.error }}</div>
      <div v-if="visits.loading" class="cln-empty">加载中…</div>
      <div v-else-if="!visits.items.length" class="cln-empty">暂无就诊记录。</div>
      <table v-else class="cln-table clickable">
        <thead>
          <tr>
            <th>就诊号</th>
            <th>患者</th>
            <th>科室 / 医生</th>
            <th>分诊</th>
            <th>状态</th>
            <th>开始时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="visit in visits.items" :key="visit.visitId" @click="openVisit(visit.visitId)">
            <td class="mono">{{ visit.visitNo }}</td>
            <td>{{ visit.patientName || visit.patientId }}</td>
            <td>{{ visit.departmentName }} / {{ visit.doctorName }}</td>
            <td>
              <StatusBadge v-if="visit.triageLevel" :value="visit.triageLevel" kind="TRIAGE_LEVELS" />
              <span v-else class="cln-muted">未分诊</span>
            </td>
            <td><StatusBadge :value="visit.status" kind="VISIT_STATUSES" /></td>
            <td>{{ dateTimeText(visit.startedAt) }}</td>
            <td @click.stop>
              <button class="cln-btn tiny" type="button" @click="openVisit(visit.visitId)">详情</button>
            </td>
          </tr>
        </tbody>
      </table>
    </article>

    <div v-if="detail.open" class="cln-modal-mask" @click.self="detail.open = false">
      <div class="cln-modal wide" role="dialog" aria-label="就诊工作台">
        <header class="cln-modal-head">
          <h3>就诊工作台</h3>
          <button class="cln-btn tiny" type="button" @click="detail.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <div v-if="detail.error" class="cln-alert danger">{{ detail.error }}</div>
          <div v-if="detail.loading" class="cln-empty">加载中…</div>
          <template v-else-if="detail.visit">
            <div class="cln-patient-head">
              <div class="cln-avatar" aria-hidden="true">{{ (detail.visit.patientName || '?').slice(0, 1) }}</div>
              <div class="cln-patient-title">
                <h4>
                  {{ detail.visit.patientName || detail.visit.patientId }}
                  <StatusBadge :value="detail.visit.status" kind="VISIT_STATUSES" />
                </h4>
                <p class="cln-muted">
                  {{ detail.visit.visitNo }} · {{ detail.visit.departmentName }} {{ detail.visit.doctorName }}
                  · {{ dateTimeText(detail.visit.startedAt) }}
                </p>
              </div>
            </div>

            <dl class="cln-detail-grid">
              <div><dt>就诊类型</dt><dd>{{ detail.visit.visitType }}</dd></div>
              <div><dt>分诊级别</dt><dd><StatusBadge v-if="detail.visit.triageLevel" :value="detail.visit.triageLevel" kind="TRIAGE_LEVELS" /><span v-else>未分诊</span></dd></div>
              <div><dt>医嘱数</dt><dd>{{ detail.orders.length }}</dd></div>
              <div><dt>病历</dt><dd>{{ detail.documents.length ? detail.documents[0].status : '未创建' }}</dd></div>
              <div><dt>收费单</dt><dd class="mono">{{ detail.visit.chargeId || '待生成' }}</dd></div>
              <div><dt>结束时间</dt><dd>{{ dateTimeText(detail.visit.finishedAt) }}</dd></div>
            </dl>

            <div v-if="detail.visit.status === 'IN_PROGRESS'" class="cln-blockers">
              <strong>结束就诊前检查</strong>
              <div v-if="!blockers.length" class="cln-alert ok">暂无阻断项，可以结束就诊。</div>
              <ul v-else>
                <li v-for="item in blockers" :key="item.key">
                  <span>{{ item.label }} · {{ item.detail }}</span>
                  <button class="cln-btn tiny" type="button" @click="goEmr(detail.visitId)">去处理</button>
                </li>
              </ul>
              <p v-if="!client.mock" class="cln-muted">
                真实模式下医嘱与病历列表接口不在契约内，结束时的阻断以服务端 422 返回为准。
              </p>
            </div>

            <div class="cln-inline wrap" style="margin-top: 12px;">
              <button class="cln-btn small primary" type="button" @click="goEmr(detail.visitId)">进入医嘱与病历</button>
              <button v-if="detail.visit.status === 'IN_PROGRESS'" class="cln-btn small" type="button" @click="openFinish">结束就诊</button>
              <button v-if="detail.visit.status === 'IN_PROGRESS'" class="cln-btn small" type="button" @click="openTransfer">转诊</button>
            </div>

            <div v-if="detail.finishOpen" class="cln-inline-panel">
              <h4 class="cln-sub-title">结束就诊</h4>
              <label class="cln-field">
                <span>诊断摘要</span>
                <textarea v-model="detail.finishForm.diagnosisSummary" rows="2" maxlength="500"></textarea>
              </label>
              <label class="cln-check">
                <input v-model="detail.finishForm.needFollowUp" type="checkbox" />
                需要复诊
              </label>
              <label v-if="detail.finishForm.needFollowUp" class="cln-field">
                <span>复诊天数</span>
                <input v-model.number="detail.finishForm.followUpDays" type="number" min="1" />
              </label>
              <div v-if="detail.finishError" class="cln-alert danger">{{ detail.finishError }}</div>
              <div class="cln-form-actions">
                <button class="cln-btn small primary" type="button" :disabled="detail.finishing" @click="submitFinish">
                  {{ detail.finishing ? '处理中…' : '确认结束' }}
                </button>
              </div>
            </div>
          </template>
        </div>
      </div>
    </div>

    <div v-if="triage.open" class="cln-modal-mask" @click.self="triage.open = false">
      <div class="cln-modal" role="dialog" aria-label="分诊记录">
        <header class="cln-modal-head">
          <h3>分诊记录 · {{ triage.ticket?.queueNo }}</h3>
          <button class="cln-btn tiny" type="button" @click="triage.open = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form grid-2">
          <label class="cln-field span-2">
            <span>分诊级别 *</span>
            <select v-model="triage.form.triageLevel">
              <option v-for="item in TRIAGE_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field"><span>体温 ℃</span><input v-model="triage.form.temperature" type="number" step="0.1" /></label>
          <label class="cln-field"><span>脉搏 次/分</span><input v-model="triage.form.pulse" type="number" /></label>
          <label class="cln-field"><span>呼吸 次/分</span><input v-model="triage.form.respiration" type="number" /></label>
          <label class="cln-field"><span>收缩压 mmHg</span><input v-model="triage.form.systolic" type="number" /></label>
          <label class="cln-field"><span>舒张压 mmHg</span><input v-model="triage.form.diastolic" type="number" /></label>
          <label class="cln-field"><span>身高 cm</span><input v-model="triage.form.height" type="number" step="0.1" /></label>
          <label class="cln-field"><span>体重 kg</span><input v-model="triage.form.weight" type="number" step="0.1" /></label>
          <label class="cln-field"><span>疼痛评分 0-10</span><input v-model="triage.form.painScore" type="number" min="0" max="10" /></label>
          <label class="cln-field span-2"><span>降级理由</span><input v-model="triage.form.overrideReason" type="text" /></label>
          <label class="cln-field span-2"><span>备注</span><textarea v-model="triage.form.note" rows="2"></textarea></label>
          <div v-if="triage.error" class="cln-alert danger span-2">{{ triage.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="triage.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="triage.loading" @click="submitTriage">
            {{ triage.loading ? '保存中…' : '保存分诊' }}
          </button>
        </footer>
      </div>
    </div>

    <div v-if="transfer.open" class="cln-modal-mask" @click.self="transfer.open = false">
      <div class="cln-modal" role="dialog" aria-label="转诊">
        <header class="cln-modal-head">
          <h3>转诊</h3>
          <button class="cln-btn tiny" type="button" @click="transfer.open = false">关闭</button>
        </header>
        <div class="cln-modal-body">
          <label class="cln-field">
            <span>目标科室 *</span>
            <select v-model="transfer.toDepartmentId">
              <option value="">请选择科室</option>
              <option v-for="item in departmentOptions" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="cln-field">
            <span>目标医生</span>
            <input v-model="transfer.toDoctorId" type="text" placeholder="可选，填写医生标识" />
          </label>
          <label class="cln-field">
            <span>转诊原因 *</span>
            <textarea v-model="transfer.reason" rows="2" maxlength="200"></textarea>
          </label>
          <div v-if="transfer.error" class="cln-alert danger">{{ transfer.error }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="transfer.open = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="transfer.submitting" @click="submitTransfer">确认转诊</button>
        </footer>
      </div>
    </div>
  </section>
</template>
