<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { attendanceStatusMeta, requestStatusMeta } from './constants'
import { formatHours, monthKey, monthLabel, percentText } from './utils'

const props = defineProps({
  client: { type: Object, required: true },
  canApprove: { type: Boolean, default: false }
})

const month = ref(monthKey())
const team = ref(null)
const loading = ref(true)
const error = ref('')
const notice = ref('')
const modal = reactive({
  open: false,
  kind: 'leave',
  action: 'approve',
  item: null,
  comment: '',
  error: '',
  busy: false
})

const monthInfo = computed(() => team.value?.month || {})
const todayInfo = computed(() => team.value?.today || {})

async function load() {
  loading.value = true
  error.value = ''
  try {
    team.value = await props.client.attendanceTeam({ month: month.value })
  } catch (e) {
    error.value = e.message || '团队考勤加载失败'
  } finally {
    loading.value = false
  }
}

function openAction(kind, action, item) {
  modal.kind = kind
  modal.action = action
  modal.item = item
  modal.comment = ''
  modal.error = ''
  modal.open = true
}

function closeModal() {
  if (modal.busy) {
    return
  }
  modal.open = false
  modal.item = null
}

async function submitAction() {
  if (!modal.item || modal.busy) {
    return
  }
  if (modal.action === 'reject' && !modal.comment.trim()) {
    modal.error = '请填写驳回原因'
    return
  }
  modal.busy = true
  modal.error = ''
  const id = modal.item.id
  const body = { comment: modal.comment.trim() }
  try {
    if (modal.kind === 'leave') {
      if (modal.action === 'approve') {
        await props.client.approveAttendanceLeave(id, body)
      } else {
        await props.client.rejectAttendanceLeave(id, body)
      }
    } else if (modal.action === 'approve') {
      await props.client.approveAttendanceOvertime(id, body)
    } else {
      await props.client.rejectAttendanceOvertime(id, body)
    }
    notice.value = `${modal.kind === 'leave' ? '请假' : '加班'}申请已${modal.action === 'approve' ? '通过' : '驳回'}`
    modal.open = false
    modal.item = null
    await load()
  } catch (e) {
    modal.error = e.message || '审批失败，请稍后重试'
  } finally {
    modal.busy = false
  }
}

onMounted(load)
</script>

<template>
  <div class="att-team">
    <StatusState v-if="loading" state="loading" title="正在加载团队考勤…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="团队考勤加载失败"
      :description="error"
      @retry="load"
    />
    <template v-else-if="team">
      <section class="hcm-card">
        <div class="hcm-card-head wrap">
          <div>
            <h3>{{ team.departmentName }} · 今日出勤</h3>
            <p class="hcm-muted">{{ team.date }} · 数据每 5 分钟同步一次</p>
          </div>
          <button class="hcm-btn small" type="button" @click="load">刷新</button>
        </div>
        <div class="att-metrics five">
          <div class="att-stat">
            <span>团队人数</span>
            <b>{{ todayInfo.total || 0 }}</b>
          </div>
          <div class="att-stat">
            <span>今日出勤</span>
            <b>{{ todayInfo.onDuty || 0 }}</b>
          </div>
          <div class="att-stat">
            <span>迟到</span>
            <b :class="{ warn: todayInfo.late }">{{ todayInfo.late || 0 }}</b>
          </div>
          <div class="att-stat">
            <span>请假</span>
            <b>{{ todayInfo.leave || 0 }}</b>
          </div>
          <div class="att-stat">
            <span>未打卡</span>
            <b :class="{ warn: todayInfo.notClocked }">{{ todayInfo.notClocked || 0 }}</b>
          </div>
        </div>
      </section>

      <section class="hcm-card">
        <div class="hcm-card-head">
          <h3>本月出勤概览</h3>
          <span class="hcm-muted">{{ monthLabel(month) }}</span>
        </div>
        <div class="att-metrics">
          <div class="att-stat">
            <span>出勤率</span>
            <b>{{ percentText(monthInfo.attendanceRate) }}</b>
          </div>
          <div class="att-stat">
            <span>人均工时</span>
            <b>{{ formatHours(monthInfo.avgWorkHours) }}</b>
          </div>
          <div class="att-stat">
            <span>加班时长</span>
            <b>{{ formatHours(monthInfo.overtimeHours) }}</b>
          </div>
          <div class="att-stat">
            <span>迟到人次</span>
            <b>{{ monthInfo.lateCount || 0 }}</b>
          </div>
        </div>
      </section>

      <section class="hcm-card hcm-list-card">
        <div class="hcm-card-head">
          <h3>成员今日状态</h3>
          <span class="hcm-muted">共 {{ team.members.length }} 人</span>
        </div>
        <div class="hcm-table-wrap">
          <table class="hcm-table att-records-table">
            <thead>
              <tr>
                <th>成员</th>
                <th>岗位</th>
                <th>班次</th>
                <th>上班</th>
                <th>下班</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in team.members" :key="item.employeeId">
                <td :data-label="'成员'">
                  <div class="hcm-person">
                    <span class="hcm-avatar" aria-hidden="true">{{ item.name.slice(-1) }}</span>
                    <div>
                      <div class="hcm-cell-main">{{ item.name }}</div>
                      <div class="hcm-cell-sub hcm-muted">{{ item.employeeNo }}</div>
                    </div>
                  </div>
                </td>
                <td :data-label="'岗位'">{{ item.positionName }}</td>
                <td :data-label="'班次'">{{ item.shiftName }}</td>
                <td :data-label="'上班'">{{ item.clockIn || '—' }}</td>
                <td :data-label="'下班'">{{ item.clockOut || '—' }}</td>
                <td :data-label="'状态'">
                  <span class="hcm-badge" :class="`tone-${attendanceStatusMeta(item.status).tone}`">
                    {{ item.statusLabel || attendanceStatusMeta(item.status).label }}
                  </span>
                  <span v-if="item.lateMinutes" class="att-flag is-warn">迟到 {{ item.lateMinutes }} 分</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="hcm-card">
        <div class="hcm-card-head">
          <h3>待审批</h3>
          <span class="hcm-muted">
            请假 {{ team.pendingLeaves.length }} 条 · 加班 {{ team.pendingOvertimes.length }} 条
          </span>
        </div>
        <p v-if="notice" class="att-notice" role="status">{{ notice }}</p>
        <p v-if="!team.pendingLeaves.length && !team.pendingOvertimes.length" class="hcm-muted hcm-empty-line">
          暂无待审批的请假与加班申请。
        </p>
        <ul v-else class="att-approval-list">
          <li v-for="item in team.pendingLeaves" :key="item.id" class="att-approval-item">
            <div class="att-approval-main">
              <div class="att-approval-title">
                <span class="att-req-type">{{ item.typeLabel }}</span>
                <strong>{{ item.applicant }} · {{ item.startDate === item.endDate ? item.startDate : `${item.startDate} 至 ${item.endDate}` }}</strong>
                <span class="hcm-badge" :class="`tone-${requestStatusMeta(item.status).tone}`">
                  {{ requestStatusMeta(item.status).label }}
                </span>
              </div>
              <p class="hcm-muted">{{ item.hours }} 小时 · {{ item.reason }}</p>
            </div>
            <div v-if="canApprove" class="att-approval-actions">
              <button class="hcm-btn small primary" type="button" @click="openAction('leave', 'approve', item)">通过</button>
              <button class="hcm-btn small" type="button" @click="openAction('leave', 'reject', item)">驳回</button>
            </div>
          </li>
          <li v-for="item in team.pendingOvertimes" :key="item.id" class="att-approval-item">
            <div class="att-approval-main">
              <div class="att-approval-title">
                <span class="att-req-type is-overtime">加班</span>
                <strong>{{ item.applicant }} · {{ item.date }} {{ item.startTime }} - {{ item.endTime }}</strong>
                <span class="hcm-badge" :class="`tone-${requestStatusMeta(item.status).tone}`">
                  {{ requestStatusMeta(item.status).label }}
                </span>
              </div>
              <p class="hcm-muted">{{ item.hours }} 小时 · {{ item.compensationLabel }} · {{ item.reason }}</p>
            </div>
            <div v-if="canApprove" class="att-approval-actions">
              <button class="hcm-btn small primary" type="button" @click="openAction('overtime', 'approve', item)">通过</button>
              <button class="hcm-btn small" type="button" @click="openAction('overtime', 'reject', item)">驳回</button>
            </div>
          </li>
        </ul>
      </section>

      <div v-if="modal.open" class="hcm-mask" role="dialog" aria-modal="true" aria-label="审批考勤申请">
        <div class="hcm-modal att-modal-sm">
          <div class="hcm-modal-head">
            <div>
              <h3>{{ modal.action === 'approve' ? '通过' : '驳回' }}{{ modal.kind === 'leave' ? '请假' : '加班' }}申请</h3>
              <p class="hcm-muted hcm-modal-sub">{{ modal.item?.applicant }} · {{ modal.item?.reason }}</p>
            </div>
            <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="closeModal">×</button>
          </div>
          <div class="hcm-modal-body">
            <label class="hcm-field">
              <span>{{ modal.action === 'approve' ? '审批意见（选填）' : '驳回原因' }}</span>
              <textarea
                v-model="modal.comment"
                rows="3"
                :aria-label="modal.action === 'approve' ? '审批意见' : '驳回原因'"
                :placeholder="modal.action === 'approve' ? '可补充说明' : '请说明驳回原因，申请人会收到通知'"
              />
            </label>
            <p v-if="modal.error" class="hcm-form-error" role="alert">{{ modal.error }}</p>
          </div>
          <div class="hcm-modal-foot">
            <button class="hcm-btn" type="button" :disabled="modal.busy" @click="closeModal">取消</button>
            <button class="hcm-btn primary" type="button" :disabled="modal.busy" @click="submitAction">
              {{ modal.busy ? '提交中…' : '确认' }}
            </button>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>
