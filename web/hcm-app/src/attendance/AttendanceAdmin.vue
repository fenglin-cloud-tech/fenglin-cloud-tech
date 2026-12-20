<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusState from '../components/StatusState.vue'
import { monthKey, monthLabel, shiftMonth, todayKey } from './utils'

const props = defineProps({
  client: { type: Object, required: true },
  meta: { type: Object, default: null },
  canSchedule: { type: Boolean, default: false },
  canClose: { type: Boolean, default: false }
})

const ADMIN_TABS = [
  { key: 'shifts', label: '班次管理' },
  { key: 'schedules', label: '排班计划' },
  { key: 'summary', label: '月度汇总' },
  { key: 'closing', label: '月结' }
]

const tab = ref('shifts')
const shifts = reactive({ items: [], loading: true, error: '' })
const schedules = reactive({ items: [], loading: false, error: '' })
const summary = reactive({ data: null, loading: false, error: '' })
const scheduleMonth = ref(monthKey())
const summaryMonth = ref(monthKey())
const currentMonth = monthKey()
const notice = ref('')

const shiftModal = reactive({
  open: false,
  mode: 'create',
  id: '',
  name: '',
  code: '',
  startTime: '09:00',
  endTime: '18:00',
  breakMinutes: 60,
  workHours: 8,
  flexible: false,
  departmentName: '',
  locationsText: '上海总部 · 丰麟大厦',
  headcount: 0,
  error: '',
  busy: false
})

const scheduleModal = reactive({
  open: false,
  date: '',
  employeeId: '',
  shiftId: '',
  remark: '',
  error: '',
  busy: false
})

const closeModal = reactive({ open: false, busy: false, error: '' })

const employeeOptions = computed(() => props.meta?.employees || [])
const shiftOptions = computed(() => shifts.items)
const nextDisabled = computed(() => scheduleMonth.value >= currentMonth)

async function loadShifts() {
  shifts.loading = true
  shifts.error = ''
  try {
    const data = await props.client.attendanceShifts()
    shifts.items = data?.items || []
  } catch (e) {
    shifts.error = e.message || '班次列表加载失败'
  } finally {
    shifts.loading = false
  }
}

async function loadSchedules() {
  schedules.loading = true
  schedules.error = ''
  try {
    const data = await props.client.attendanceSchedules({ month: scheduleMonth.value })
    schedules.items = data?.items || []
  } catch (e) {
    schedules.error = e.message || '排班计划加载失败'
  } finally {
    schedules.loading = false
  }
}

async function loadSummary() {
  summary.loading = true
  summary.error = ''
  try {
    summary.data = await props.client.attendanceSummary({ month: summaryMonth.value })
  } catch (e) {
    summary.error = e.message || '月度汇总加载失败'
  } finally {
    summary.loading = false
  }
}

function openShift(shift = null) {
  if (!props.canSchedule) {
    return
  }
  shiftModal.mode = shift ? 'edit' : 'create'
  shiftModal.id = shift?.id || ''
  shiftModal.name = shift?.name || ''
  shiftModal.code = shift?.code || ''
  shiftModal.startTime = shift?.startTime || '09:00'
  shiftModal.endTime = shift?.endTime || '18:00'
  shiftModal.breakMinutes = shift?.breakMinutes || 60
  shiftModal.workHours = shift?.workHours || 8
  shiftModal.flexible = Boolean(shift?.flexible)
  shiftModal.departmentName = shift?.departmentName || ''
  shiftModal.locationsText = (shift?.locations || ['上海总部 · 丰麟大厦']).join('，')
  shiftModal.headcount = shift?.headcount || 0
  shiftModal.error = ''
  shiftModal.open = true
}

async function submitShift() {
  if (shiftModal.busy) {
    return
  }
  shiftModal.busy = true
  shiftModal.error = ''
  try {
    const payload = {
      name: shiftModal.name.trim(),
      code: shiftModal.code.trim(),
      startTime: shiftModal.startTime,
      endTime: shiftModal.endTime,
      breakMinutes: Number(shiftModal.breakMinutes),
      workHours: Number(shiftModal.workHours),
      flexible: shiftModal.flexible,
      departmentName: shiftModal.departmentName.trim(),
      locations: shiftModal.locationsText.split(/[，,]/).map(item => item.trim()).filter(Boolean),
      headcount: Number(shiftModal.headcount)
    }
    if (shiftModal.mode === 'edit') {
      await props.client.updateAttendanceShift(shiftModal.id, payload)
    } else {
      await props.client.createAttendanceShift(payload)
    }
    shiftModal.open = false
    notice.value = `班次「${payload.name}」已保存`
    await loadShifts()
  } catch (e) {
    shiftModal.error = e.message || '班次保存失败'
  } finally {
    shiftModal.busy = false
  }
}

function openSchedule() {
  if (!props.canSchedule) {
    return
  }
  scheduleModal.date = scheduleMonth.value === currentMonth ? todayKey() : `${scheduleMonth.value}-01`
  scheduleModal.employeeId = employeeOptions.value[0]?.id || ''
  scheduleModal.shiftId = shiftOptions.value[0]?.id || ''
  scheduleModal.remark = ''
  scheduleModal.error = ''
  scheduleModal.open = true
}

async function submitSchedule() {
  if (scheduleModal.busy) {
    return
  }
  scheduleModal.busy = true
  scheduleModal.error = ''
  try {
    await props.client.createAttendanceSchedule({
      date: scheduleModal.date,
      employeeId: scheduleModal.employeeId,
      shiftId: scheduleModal.shiftId,
      remark: scheduleModal.remark.trim()
    })
    scheduleModal.open = false
    notice.value = '排班已创建，员工将在考勤首页看到今日班次'
    await loadSchedules()
  } catch (e) {
    scheduleModal.error = e.message || '排班创建失败'
  } finally {
    scheduleModal.busy = false
  }
}

function openClose() {
  if (!props.canClose || summary.data?.status === 'CLOSED') {
    return
  }
  closeModal.error = ''
  closeModal.open = true
}

async function submitClose() {
  if (closeModal.busy) {
    return
  }
  closeModal.busy = true
  closeModal.error = ''
  try {
    await props.client.closeAttendanceSummary(summaryMonth.value, {
      operator: props.meta?.currentEmployee?.name ? `${props.meta.currentEmployee.name}` : ''
    })
    closeModal.open = false
    notice.value = `${summaryMonth.value} 考勤已月结，数据锁定并同步薪酬核算`
    await loadSummary()
  } catch (e) {
    closeModal.error = e.message || '月结失败，请稍后重试'
  } finally {
    closeModal.busy = false
  }
}

function changeScheduleMonth(delta) {
  const next = shiftMonth(scheduleMonth.value, delta)
  if (next > currentMonth) {
    return
  }
  scheduleMonth.value = next
  loadSchedules()
}

watch(tab, key => {
  if (key === 'schedules' && !schedules.items.length) {
    loadSchedules()
  }
  if ((key === 'summary' || key === 'closing') && !summary.data) {
    loadSummary()
  }
})

onMounted(() => {
  loadShifts()
})
</script>

<template>
  <div class="att-admin">
    <div class="att-subtabs" role="tablist" aria-label="考勤管理">
      <button
        v-for="item in ADMIN_TABS"
        :key="item.key"
        class="att-subtab"
        :class="{ active: tab === item.key }"
        type="button"
        role="tab"
        :aria-selected="tab === item.key"
        @click="tab = item.key"
      >
        {{ item.label }}
      </button>
    </div>

    <p v-if="notice" class="att-notice" role="status">{{ notice }}</p>

    <template v-if="tab === 'shifts'">
      <StatusState v-if="shifts.loading" state="loading" title="正在加载班次…" />
      <StatusState
        v-else-if="shifts.error"
        state="error"
        title="班次列表加载失败"
        :description="shifts.error"
        @retry="loadShifts"
      />
      <section v-else class="hcm-card hcm-list-card">
        <div class="hcm-card-head">
          <h3>班次管理</h3>
          <div class="att-card-actions">
            <span class="hcm-muted">共 {{ shifts.items.length }} 个班次</span>
            <button v-if="canSchedule" class="hcm-btn primary small" type="button" @click="openShift()">新建班次</button>
          </div>
        </div>
        <StatusState v-if="!shifts.items.length" state="empty" title="暂无班次" description="新建班次后可用于排班。" />
        <div v-else class="hcm-table-wrap">
          <table class="hcm-table">
            <thead>
              <tr>
                <th>班次</th>
                <th>编码</th>
                <th>时间</th>
                <th>工时</th>
                <th>适用部门</th>
                <th>排班人数</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in shifts.items" :key="item.id">
                <td :data-label="'班次'">
                  <div class="hcm-cell-main">{{ item.name }}</div>
                  <div class="hcm-cell-sub hcm-muted">{{ item.flexible ? '弹性班次' : '固定班次' }}</div>
                </td>
                <td :data-label="'编码'">{{ item.code }}</td>
                <td :data-label="'时间'">{{ item.startTime }} - {{ item.endTime }}</td>
                <td :data-label="'工时'">{{ item.workHours }} 小时</td>
                <td :data-label="'适用部门'">{{ item.departmentName || '全公司' }}</td>
                <td :data-label="'排班人数'">{{ item.headcount || 0 }} 人</td>
                <td :data-label="'操作'" class="right">
                  <button v-if="canSchedule" class="hcm-btn small" type="button" @click="openShift(item)">编辑</button>
                  <span v-else class="hcm-muted">只读</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <template v-else-if="tab === 'schedules'">
      <div class="att-month-bar">
        <button class="hcm-btn small" type="button" aria-label="上一月" @click="changeScheduleMonth(-1)">上一月</button>
        <strong>{{ monthLabel(scheduleMonth) }}</strong>
        <button class="hcm-btn small" type="button" aria-label="下一月" :disabled="nextDisabled" @click="changeScheduleMonth(1)">
          下一月
        </button>
        <button v-if="canSchedule" class="hcm-btn primary small" type="button" @click="openSchedule">新增排班</button>
      </div>
      <StatusState v-if="schedules.loading" state="loading" title="正在加载排班计划…" />
      <StatusState
        v-else-if="schedules.error"
        state="error"
        title="排班计划加载失败"
        :description="schedules.error"
        @retry="loadSchedules"
      />
      <section v-else class="hcm-card hcm-list-card">
        <div class="hcm-card-head">
          <h3>排班计划</h3>
          <span class="hcm-muted">共 {{ schedules.items.length }} 条排班</span>
        </div>
        <StatusState v-if="!schedules.items.length" state="empty" title="本月暂无排班" description="点击「新增排班」为员工安排班次。" />
        <div v-else class="hcm-table-wrap">
          <table class="hcm-table">
            <thead>
              <tr>
                <th>日期</th>
                <th>员工</th>
                <th>部门</th>
                <th>班次</th>
                <th>状态</th>
                <th>备注</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in schedules.items" :key="item.id">
                <td :data-label="'日期'">{{ item.date }}</td>
                <td :data-label="'员工'">{{ item.employeeName }}</td>
                <td :data-label="'部门'">{{ item.departmentName }}</td>
                <td :data-label="'班次'">{{ item.shiftName }}</td>
                <td :data-label="'状态'">
                  <span class="hcm-badge" :class="item.status === 'CONFIRMED' ? 'tone-ok' : 'tone-info'">
                    {{ item.status === 'CONFIRMED' ? '已确认' : '待确认' }}
                  </span>
                </td>
                <td :data-label="'备注'">{{ item.remark || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <template v-else-if="tab === 'summary' || tab === 'closing'">
      <div class="att-month-bar">
        <button class="hcm-btn small" type="button" aria-label="上一月" @click="summaryMonth = shiftMonth(summaryMonth, -1); loadSummary()">
          上一月
        </button>
        <strong>{{ monthLabel(summaryMonth) }}</strong>
        <button class="hcm-btn small" type="button" aria-label="下一月" :disabled="summaryMonth >= currentMonth" @click="summaryMonth = shiftMonth(summaryMonth, 1); loadSummary()">
          下一月
        </button>
      </div>
      <StatusState v-if="summary.loading" state="loading" title="正在加载月度汇总…" />
      <StatusState
        v-else-if="summary.error"
        state="error"
        title="月度汇总加载失败"
        :description="summary.error"
        @retry="loadSummary"
      />
      <template v-else-if="summary.data">
        <section class="hcm-card">
          <div class="hcm-card-head wrap">
            <div>
              <h3>月度考勤汇总</h3>
              <p class="hcm-muted">{{ summary.data.employeeCount }} 人 · 应出勤 {{ summary.data.workDays }} 天</p>
            </div>
            <span class="hcm-badge" :class="summary.data.status === 'CLOSED' ? 'tone-ok' : 'tone-warn'">
              {{ summary.data.statusLabel }}
            </span>
          </div>
          <div class="att-metrics five">
            <div class="att-stat">
              <span>出勤率</span>
              <b>{{ summary.data.attendanceRate }}%</b>
            </div>
            <div class="att-stat">
              <span>迟到 / 早退</span>
              <b>{{ summary.data.lateCount }} / {{ summary.data.earlyCount }}</b>
            </div>
            <div class="att-stat">
              <span>缺勤</span>
              <b>{{ summary.data.missingCount }}</b>
            </div>
            <div class="att-stat">
              <span>请假</span>
              <b>{{ summary.data.leaveDays }} 天</b>
            </div>
            <div class="att-stat">
              <span>加班</span>
              <b>{{ summary.data.overtimeHours }} 小时</b>
            </div>
          </div>
        </section>

        <section v-if="tab === 'summary'" class="hcm-card hcm-list-card">
          <div class="hcm-card-head">
            <h3>部门汇总</h3>
            <span class="hcm-muted">按部门统计出勤与异常</span>
          </div>
          <div class="hcm-table-wrap">
            <table class="hcm-table">
              <thead>
                <tr>
                  <th>部门</th>
                  <th>人数</th>
                  <th>出勤率</th>
                  <th>迟到</th>
                  <th>早退</th>
                  <th>缺勤</th>
                  <th>请假</th>
                  <th>加班</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in summary.data.byDepartment" :key="item.departmentId">
                  <td :data-label="'部门'">{{ item.departmentName }}</td>
                  <td :data-label="'人数'">{{ item.employeeCount }}</td>
                  <td :data-label="'出勤率'">{{ item.attendanceRate }}%</td>
                  <td :data-label="'迟到'">{{ item.lateCount }}</td>
                  <td :data-label="'早退'">{{ item.earlyCount }}</td>
                  <td :data-label="'缺卡'">{{ item.missingCount }}</td>
                  <td :data-label="'请假'">{{ item.leaveDays }} 天</td>
                  <td :data-label="'加班'">{{ item.overtimeHours }} 小时</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <section v-else class="hcm-card att-close-card">
          <div class="hcm-card-head">
            <h3>考勤月结</h3>
            <span class="hcm-muted">月结后数据锁定，作为薪酬核算依据</span>
          </div>
          <dl class="hcm-kv att-day-kv">
            <dt>结算月份</dt>
            <dd>{{ monthLabel(summary.data.month) }}</dd>
            <dt>当前状态</dt>
            <dd>{{ summary.data.statusLabel }}</dd>
            <dt>出勤率</dt>
            <dd>{{ summary.data.attendanceRate }}%</dd>
            <dt>加班时长</dt>
            <dd>{{ summary.data.overtimeHours }} 小时</dd>
            <dt>月结时间</dt>
            <dd>{{ summary.data.closedAt || '—' }}</dd>
            <dt>操作人</dt>
            <dd>{{ summary.data.closedBy || '—' }}</dd>
          </dl>
          <p v-if="summary.data.status === 'CLOSED'" class="att-notice">
            本月已完成月结。如需调整考勤数据，请由 HR 发起反月结后再修改。
          </p>
          <div v-else class="att-close-actions">
            <p class="hcm-muted">
              月结将汇总全员出勤、请假与加班数据并锁定当月记录，锁定后不可直接修改打卡记录。
            </p>
            <button class="hcm-btn primary" type="button" :disabled="!canClose" @click="openClose">
              执行月结
            </button>
          </div>
        </section>
      </template>
    </template>

    <div v-if="shiftModal.open" class="hcm-mask" role="dialog" aria-modal="true" aria-label="班次编辑">
      <div class="hcm-modal">
        <div class="hcm-modal-head">
          <div>
            <h3>{{ shiftModal.mode === 'edit' ? '编辑班次' : '新建班次' }}</h3>
            <p class="hcm-muted hcm-modal-sub">班次时间用于判定迟到、早退与加班</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="shiftModal.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-form-grid">
            <label class="hcm-field">
              <span>班次名称</span>
              <input v-model="shiftModal.name" type="text" aria-label="班次名称" placeholder="如：标准班（09:00-18:00）" />
            </label>
            <label class="hcm-field">
              <span>班次编码</span>
              <input v-model="shiftModal.code" type="text" aria-label="班次编码" placeholder="如：STD" />
            </label>
            <label class="hcm-field">
              <span>上班时间</span>
              <input v-model="shiftModal.startTime" type="time" aria-label="上班时间" />
            </label>
            <label class="hcm-field">
              <span>下班时间</span>
              <input v-model="shiftModal.endTime" type="time" aria-label="下班时间" />
            </label>
            <label class="hcm-field">
              <span>休息时长（分钟）</span>
              <input v-model="shiftModal.breakMinutes" type="number" min="0" aria-label="休息时长" />
            </label>
            <label class="hcm-field">
              <span>标准工时（小时）</span>
              <input v-model="shiftModal.workHours" type="number" min="1" max="12" aria-label="标准工时" />
            </label>
            <label class="hcm-field">
              <span>适用部门</span>
              <input v-model="shiftModal.departmentName" type="text" aria-label="适用部门" placeholder="留空表示全公司" />
            </label>
            <label class="hcm-field">
              <span>排班人数</span>
              <input v-model="shiftModal.headcount" type="number" min="0" aria-label="排班人数" />
            </label>
          </div>
          <label class="hcm-field att-reason-field">
            <span>打卡地点</span>
            <input v-model="shiftModal.locationsText" type="text" aria-label="打卡地点" placeholder="多个地点用逗号分隔" />
          </label>
          <label class="hcm-checkbox">
            <input v-model="shiftModal.flexible" type="checkbox" />
            弹性班次（允许在班次时间前后浮动）
          </label>
          <p v-if="shiftModal.error" class="hcm-form-error" role="alert">{{ shiftModal.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn" type="button" :disabled="shiftModal.busy" @click="shiftModal.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="shiftModal.busy" @click="submitShift">
            {{ shiftModal.busy ? '保存中…' : '保存班次' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="scheduleModal.open" class="hcm-mask" role="dialog" aria-modal="true" aria-label="新增排班">
      <div class="hcm-modal att-modal-sm">
        <div class="hcm-modal-head">
          <div>
            <h3>新增排班</h3>
            <p class="hcm-muted hcm-modal-sub">为员工安排在指定日期使用的班次</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="scheduleModal.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <label class="hcm-field">
            <span>排班日期</span>
            <input v-model="scheduleModal.date" type="date" aria-label="排班日期" />
          </label>
          <label class="hcm-field">
            <span>员工</span>
            <select v-model="scheduleModal.employeeId" aria-label="排班员工">
              <option v-for="item in employeeOptions" :key="item.id" :value="item.id">
                {{ item.name }} · {{ item.departmentName }}
              </option>
            </select>
          </label>
          <label class="hcm-field">
            <span>班次</span>
            <select v-model="scheduleModal.shiftId" aria-label="排班班次">
              <option v-for="item in shiftOptions" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="hcm-field">
            <span>备注</span>
            <input v-model="scheduleModal.remark" type="text" aria-label="排班备注" placeholder="选填" />
          </label>
          <p v-if="scheduleModal.error" class="hcm-form-error" role="alert">{{ scheduleModal.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn" type="button" :disabled="scheduleModal.busy" @click="scheduleModal.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="scheduleModal.busy" @click="submitSchedule">
            {{ scheduleModal.busy ? '保存中…' : '保存排班' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="closeModal.open" class="hcm-mask" role="dialog" aria-modal="true" aria-label="考勤月结确认">
      <div class="hcm-modal att-modal-sm">
        <div class="hcm-modal-head">
          <div>
            <h3>确认执行月结？</h3>
            <p class="hcm-muted hcm-modal-sub">{{ monthLabel(summaryMonth) }} · 月结后当月考勤数据锁定</p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="closeModal.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <ul class="att-close-list">
            <li>汇总全员出勤、请假与加班数据，生成月度考勤结果。</li>
            <li>锁定当月打卡、异常与排班记录，禁止直接修改。</li>
            <li>结果同步至薪酬核算，如需调整须先反月结。</li>
          </ul>
          <p v-if="closeModal.error" class="hcm-form-error" role="alert">{{ closeModal.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn" type="button" :disabled="closeModal.busy" @click="closeModal.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="closeModal.busy" @click="submitClose">
            {{ closeModal.busy ? '月结中…' : '确认月结' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
