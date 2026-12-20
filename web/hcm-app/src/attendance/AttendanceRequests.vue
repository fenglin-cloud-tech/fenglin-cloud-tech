<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusState from '../components/StatusState.vue'
import {
  COMPENSATION_TYPES,
  LEAVE_TYPES,
  OVERTIME_TYPES,
  REQUEST_KINDS,
  REQUEST_STATUSES,
  requestStatusMeta
} from './constants'
import { todayKey } from './utils'

const props = defineProps({
  client: { type: Object, required: true },
  meta: { type: Object, default: null },
  mine: { type: Boolean, default: false }
})

const kind = ref('leave')
const status = ref('ALL')
const list = reactive({ items: [], loading: false, error: '' })
const notice = ref('')
const formOpen = ref(false)
const submitting = ref(false)
const formError = ref('')

const leaveTypes = computed(() => (props.meta?.leaveTypes?.length ? props.meta.leaveTypes : LEAVE_TYPES))
const overtimeTypes = computed(() =>
  props.meta?.overtimeTypes?.length ? props.meta.overtimeTypes : OVERTIME_TYPES
)
const compensationTypes = computed(() =>
  props.meta?.compensationTypes?.length ? props.meta.compensationTypes : COMPENSATION_TYPES
)

const form = reactive({
  type: 'ANNUAL',
  startDate: todayKey(),
  endDate: todayKey(),
  days: 1,
  hours: 4,
  reason: '',
  handover: '',
  date: todayKey(),
  startTime: '19:00',
  endTime: '21:00',
  overtimeType: 'WORKDAY',
  compensation: 'COMP_TIME'
})

const kindLabel = computed(() => REQUEST_KINDS.find(item => item.key === kind.value)?.label || '申请')

function resetForm() {
  form.type = 'ANNUAL'
  form.startDate = todayKey()
  form.endDate = todayKey()
  form.days = 1
  form.hours = 4
  form.reason = ''
  form.handover = ''
  form.date = todayKey()
  form.startTime = '19:00'
  form.endTime = '21:00'
  form.overtimeType = 'WORKDAY'
  form.compensation = 'COMP_TIME'
  formError.value = ''
}

function openForm() {
  resetForm()
  formOpen.value = true
}

function closeForm() {
  if (submitting.value) {
    return
  }
  formOpen.value = false
}

async function load() {
  list.loading = true
  list.error = ''
  try {
    if (kind.value === 'overtime') {
      const data = await props.client.attendanceOvertimes({
        status: status.value,
        page: 1,
        size: 20,
        mine: props.mine ? '1' : ''
      })
      list.items = data?.items || []
    } else {
      const params = { status: status.value, page: 1, size: 20, mine: props.mine ? '1' : '' }
      if (kind.value === 'comp') {
        params.type = 'COMP'
      }
      const data = await props.client.attendanceLeaves(params)
      const items = data?.items || []
      list.items = kind.value === 'leave' ? items.filter(item => item.type !== 'COMP') : items
    }
  } catch (e) {
    list.error = e.message || '申请列表加载失败'
  } finally {
    list.loading = false
  }
}

async function submit() {
  if (submitting.value) {
    return
  }
  if (!form.reason.trim()) {
    formError.value = '请填写申请事由'
    return
  }
  submitting.value = true
  formError.value = ''
  try {
    if (kind.value === 'overtime') {
      await props.client.createAttendanceOvertime({
        date: form.date,
        startTime: form.startTime,
        endTime: form.endTime,
        type: form.overtimeType,
        compensation: form.compensation,
        reason: form.reason.trim()
      })
    } else if (kind.value === 'comp') {
      await props.client.createAttendanceLeave({
        type: 'COMP',
        startDate: form.startDate,
        endDate: form.startDate,
        days: Number(form.hours) >= 8 ? 1 : 0.5,
        hours: Number(form.hours),
        reason: form.reason.trim(),
        handover: form.handover.trim()
      })
    } else {
      await props.client.createAttendanceLeave({
        type: form.type,
        startDate: form.startDate,
        endDate: form.endDate,
        days: Number(form.days),
        hours: Number(form.days) * 8,
        reason: form.reason.trim(),
        handover: form.handover.trim()
      })
    }
    formOpen.value = false
    notice.value = `${kindLabel.value}申请已提交，等待直属经理审批`
    await load()
  } catch (e) {
    formError.value = e.message || '提交失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

function typeLabel(item) {
  if (kind.value === 'overtime') {
    return item.typeLabel || item.type
  }
  if (kind.value === 'comp') {
    return '调休'
  }
  return item.typeLabel || item.type
}

function rangeText(item) {
  if (kind.value === 'overtime') {
    return `${item.date} ${item.startTime} - ${item.endTime} · ${item.hours} 小时`
  }
  const same = item.startDate === item.endDate
  const range = same ? item.startDate : `${item.startDate} 至 ${item.endDate}`
  return `${range} · ${item.hours} 小时`
}

watch([kind, status], load)
onMounted(load)
</script>

<template>
  <div class="att-requests">
    <div class="att-kind-tabs" role="tablist" aria-label="申请类型">
      <button
        v-for="item in REQUEST_KINDS"
        :key="item.key"
        class="att-kind-tab"
        :class="{ active: kind === item.key }"
        type="button"
        role="tab"
        :aria-selected="kind === item.key"
        @click="kind = item.key"
      >
        <strong>{{ item.label }}</strong>
        <span>{{ item.desc }}</span>
      </button>
    </div>

    <section class="hcm-card att-req-toolbar">
      <div class="att-req-filters">
        <label class="hcm-field">
          <span>状态</span>
          <select v-model="status" aria-label="按状态筛选申请">
            <option value="ALL">全部状态</option>
            <option v-for="item in REQUEST_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button class="hcm-btn primary" type="button" @click="openForm">新建{{ kindLabel }}申请</button>
      </div>
    </section>

    <p v-if="notice" class="att-notice" role="status">{{ notice }}</p>

    <StatusState v-if="list.loading" state="loading" title="正在加载申请列表…" />
    <StatusState
      v-else-if="list.error"
      state="error"
      title="申请列表加载失败"
      :description="list.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!list.items.length"
      state="empty"
      :title="`暂无${kindLabel}申请`"
      description="点击「新建申请」发起流程，提交后可在此查看审批进度。"
    >
      <template #action>
        <button class="hcm-btn" type="button" @click="openForm">新建{{ kindLabel }}申请</button>
      </template>
    </StatusState>

    <ul v-else class="att-req-list">
      <li v-for="item in list.items" :key="item.id" class="att-req-item">
        <div class="att-req-main">
          <div class="att-req-title">
            <span class="att-req-type">{{ typeLabel(item) }}</span>
            <strong>{{ rangeText(item) }}</strong>
            <span class="hcm-badge" :class="`tone-${requestStatusMeta(item.status).tone}`">
              {{ requestStatusMeta(item.status).label }}
            </span>
          </div>
          <p class="att-req-reason">{{ item.reason }}</p>
          <p class="hcm-muted att-req-meta">
            提交 {{ item.submittedAt }}
            <template v-if="item.approver"> · 审批人 {{ item.approver }}</template>
            <template v-if="item.comment"> · 意见：{{ item.comment }}</template>
          </p>
        </div>
        <div v-if="item.applicant" class="att-req-applicant">
          <span>{{ item.applicant }}</span>
          <small class="hcm-muted">{{ item.departmentName }}</small>
        </div>
      </li>
    </ul>

    <div v-if="formOpen" class="hcm-mask" role="dialog" aria-modal="true" aria-label="新建考勤申请">
      <div class="hcm-modal">
        <div class="hcm-modal-head">
          <div>
            <h3>新建{{ kindLabel }}申请</h3>
            <p class="hcm-muted hcm-modal-sub">申请提交后进入直属经理审批流，审批结果同步到我的考勤。</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="closeForm">×</button>
        </div>
        <div class="hcm-modal-body">
          <div v-if="kind === 'leave'" class="hcm-form-grid">
            <label class="hcm-field">
              <span>假期类型</span>
              <select v-model="form.type" aria-label="假期类型">
                <option v-for="item in leaveTypes.filter(entry => entry.value !== 'COMP')" :key="item.value" :value="item.value">
                  {{ item.label }}
                </option>
              </select>
            </label>
            <label class="hcm-field">
              <span>申请天数</span>
              <input v-model="form.days" type="number" min="0.5" step="0.5" aria-label="申请天数" />
            </label>
            <label class="hcm-field">
              <span>开始日期</span>
              <input v-model="form.startDate" type="date" aria-label="开始日期" />
            </label>
            <label class="hcm-field">
              <span>结束日期</span>
              <input v-model="form.endDate" type="date" aria-label="结束日期" />
            </label>
            <label class="hcm-field">
              <span>工作交接</span>
              <input v-model="form.handover" type="text" aria-label="工作交接" placeholder="选填，交接同事姓名" />
            </label>
          </div>

          <div v-else-if="kind === 'comp'" class="hcm-form-grid">
            <label class="hcm-field">
              <span>调休日期</span>
              <input v-model="form.startDate" type="date" aria-label="调休日期" />
            </label>
            <label class="hcm-field">
              <span>调休时长（小时）</span>
              <input v-model="form.hours" type="number" min="1" max="8" step="1" aria-label="调休时长" />
            </label>
            <label class="hcm-field">
              <span>工作交接</span>
              <input v-model="form.handover" type="text" aria-label="工作交接" placeholder="选填，交接同事姓名" />
            </label>
            <label class="hcm-field">
              <span>可用加班时长</span>
              <input :value="`${form.hours} 小时（从已审批加班中抵扣）`" type="text" aria-label="可用加班时长" disabled />
            </label>
          </div>

          <div v-else class="hcm-form-grid">
            <label class="hcm-field">
              <span>加班日期</span>
              <input v-model="form.date" type="date" aria-label="加班日期" />
            </label>
            <label class="hcm-field">
              <span>加班类型</span>
              <select v-model="form.overtimeType" aria-label="加班类型">
                <option v-for="item in overtimeTypes" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="hcm-field">
              <span>开始时间</span>
              <input v-model="form.startTime" type="time" aria-label="加班开始时间" />
            </label>
            <label class="hcm-field">
              <span>结束时间</span>
              <input v-model="form.endTime" type="time" aria-label="加班结束时间" />
            </label>
            <label class="hcm-field">
              <span>补偿方式</span>
              <select v-model="form.compensation" aria-label="补偿方式">
                <option v-for="item in compensationTypes" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
          </div>

          <label class="hcm-field att-reason-field">
            <span>申请事由</span>
            <textarea v-model="form.reason" rows="3" aria-label="申请事由" placeholder="请说明请假 / 加班 / 调休原因，便于审批人判断" />
          </label>
          <p v-if="formError" class="hcm-form-error" role="alert">{{ formError }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn" type="button" :disabled="submitting" @click="closeForm">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="submitting" @click="submit">
            {{ submitting ? '提交中…' : '提交申请' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
