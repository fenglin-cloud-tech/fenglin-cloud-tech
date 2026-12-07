<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { PageHeader, formatDateTime } from '@fenglin/ui-admin'
import {
  talentApi,
  type TalentAttendanceRecord,
  type TalentAttendanceRule,
  type TalentAttendanceSummary,
  type TalentEmployeeListItem,
  type TalentId,
  type TalentShiftAssignment,
  type TalentWorkShift,
} from '@fenglin/api-client'
import { describeError } from '@/utils/error'

const activeTab = ref('schedule')
const month = ref(new Date().toISOString().slice(0, 7))
const calendarDate = ref(new Date())
const employeeFilter = ref<TalentId | ''>('')

const employees = ref<TalentEmployeeListItem[]>([])
const shifts = ref<TalentWorkShift[]>([])
const rules = ref<TalentAttendanceRule[]>([])
const schedules = ref<TalentShiftAssignment[]>([])
const exceptions = ref<TalentAttendanceRecord[]>([])
const exceptionTotal = ref(0)
const exceptionPage = ref(1)
const summary = ref<TalentAttendanceSummary | null>(null)

const scheduleLoading = ref(false)
const scheduleError = ref('')
const shiftLoading = ref(false)
const shiftError = ref('')
const ruleLoading = ref(false)
const ruleError = ref('')
const exceptionLoading = ref(false)
const exceptionError = ref('')
const summaryLoading = ref(false)
const summaryError = ref('')

const attStatusLabels: Record<string, string> = {
  NORMAL: '正常',
  LATE: '迟到',
  EARLY: '早退',
  LATE_EARLY: '迟到且早退',
  MISSING: '缺卡',
  ABSENT: '缺勤',
  MAKEUP: '补卡',
}
const missingPolicyLabels: Record<string, string> = { EXCEPTION: '记异常（缺卡）', ABSENT: '记缺勤' }

function label(map: Record<string, string>, value?: string) {
  return (value && map[value]) || value || '-'
}

function hoursOf(minutes?: number) {
  return minutes === undefined || minutes === null ? '-' : (minutes / 60).toFixed(1)
}

function monthRange() {
  const year = Number(month.value.slice(0, 4)) || new Date().getFullYear()
  const monthNo = Number(month.value.slice(5, 7)) || new Date().getMonth() + 1
  const lastDay = new Date(year, monthNo, 0).getDate()
  return { from: `${month.value}-01`, to: `${month.value}-${String(lastDay).padStart(2, '0')}` }
}

const schedulesByDate = computed(() => {
  const map = new Map<string, TalentShiftAssignment[]>()
  for (const item of schedules.value) {
    const list = map.get(item.schedule_date) ?? []
    list.push(item)
    map.set(item.schedule_date, list)
  }
  return map
})

function dayAssignments(day: string) {
  return schedulesByDate.value.get(day) ?? []
}

async function loadEmployees() {
  try {
    const data = await talentApi.employees.list({ page: 1, size: 200 })
    employees.value = data.records
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

async function loadShifts() {
  shiftLoading.value = true
  shiftError.value = ''
  try {
    shifts.value = await talentApi.attendance.shifts()
  } catch (err) {
    shiftError.value = describeError(err)
  } finally {
    shiftLoading.value = false
  }
}

async function loadRules() {
  ruleLoading.value = true
  ruleError.value = ''
  try {
    rules.value = await talentApi.attendance.rules()
  } catch (err) {
    ruleError.value = describeError(err)
  } finally {
    ruleLoading.value = false
  }
}

async function loadSchedules() {
  scheduleLoading.value = true
  scheduleError.value = ''
  const range = monthRange()
  try {
    schedules.value = await talentApi.attendance.schedules({
      employeeId: employeeFilter.value || undefined,
      from: range.from,
      to: range.to,
    })
  } catch (err) {
    scheduleError.value = describeError(err)
  } finally {
    scheduleLoading.value = false
  }
}

async function loadExceptions() {
  exceptionLoading.value = true
  exceptionError.value = ''
  const range = monthRange()
  try {
    const data = await talentApi.attendance.exceptions({
      from: range.from,
      to: range.to,
      page: exceptionPage.value,
      size: 20,
    })
    exceptions.value = data.records
    exceptionTotal.value = data.total
  } catch (err) {
    exceptionError.value = describeError(err)
  } finally {
    exceptionLoading.value = false
  }
}

async function loadSummary() {
  summaryLoading.value = true
  summaryError.value = ''
  try {
    summary.value = await talentApi.attendance.summary({
      month: month.value || undefined,
      employeeId: employeeFilter.value || undefined,
    })
  } catch (err) {
    summaryError.value = describeError(err)
  } finally {
    summaryLoading.value = false
  }
}

function changeMonth() {
  calendarDate.value = new Date(`${month.value}-01T00:00:00`)
  exceptionPage.value = 1
  void loadSchedules()
  void loadExceptions()
  void loadSummary()
}

function refresh() {
  void loadShifts()
  void loadRules()
  void loadSchedules()
  void loadExceptions()
  void loadSummary()
}

// ---------- 班次 ----------

const shiftDialog = reactive({ visible: false, saving: false, error: '' })
const editingShiftId = ref<TalentId | ''>('')
const shiftForm = reactive({
  code: '',
  name: '',
  work_start: '09:00',
  work_end: '18:00',
  cross_day: false,
  break_minutes: 0,
  late_grace_minutes: 0,
  early_grace_minutes: 0,
  status: 'ACTIVE',
  version: undefined as number | undefined,
})

function openCreateShift() {
  editingShiftId.value = ''
  Object.assign(shiftForm, {
    code: '',
    name: '',
    work_start: '09:00',
    work_end: '18:00',
    cross_day: false,
    break_minutes: 0,
    late_grace_minutes: 0,
    early_grace_minutes: 0,
    status: 'ACTIVE',
    version: undefined,
  })
  shiftDialog.error = ''
  shiftDialog.visible = true
}

function openEditShift(row: TalentWorkShift) {
  editingShiftId.value = row.id
  Object.assign(shiftForm, {
    code: row.code,
    name: row.name,
    work_start: row.work_start,
    work_end: row.work_end,
    cross_day: row.cross_day,
    break_minutes: row.break_minutes,
    late_grace_minutes: row.late_grace_minutes,
    early_grace_minutes: row.early_grace_minutes,
    status: row.status,
    version: row.version,
  })
  shiftDialog.error = ''
  shiftDialog.visible = true
}

async function saveShift() {
  if (!shiftForm.code.trim() || !shiftForm.name.trim()) {
    shiftDialog.error = '请填写班次编码与名称'
    return
  }
  shiftDialog.saving = true
  shiftDialog.error = ''
  try {
    const body = {
      code: shiftForm.code.trim(),
      name: shiftForm.name.trim(),
      work_start: shiftForm.work_start,
      work_end: shiftForm.work_end,
      cross_day: shiftForm.cross_day,
      break_minutes: shiftForm.break_minutes,
      late_grace_minutes: shiftForm.late_grace_minutes,
      early_grace_minutes: shiftForm.early_grace_minutes,
      status: shiftForm.status,
      version: shiftForm.version,
    }
    if (editingShiftId.value === '') {
      await talentApi.attendance.createShift(body)
      ElMessage.success('班次已创建')
    } else {
      await talentApi.attendance.updateShift(editingShiftId.value, body)
      ElMessage.success('班次已更新')
    }
    shiftDialog.visible = false
    await loadShifts()
  } catch (err) {
    shiftDialog.error = describeError(err)
  } finally {
    shiftDialog.saving = false
  }
}

async function removeShift(row: TalentWorkShift) {
  try {
    await ElMessageBox.confirm(`确认删除班次「${row.name}」？`, '删除班次', { type: 'warning' })
    await talentApi.attendance.deleteShift(row.id)
    ElMessage.success('班次已删除')
    await loadShifts()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

// ---------- 规则 ----------

const ruleDialog = reactive({ visible: false, saving: false, error: '' })
const editingRuleId = ref<TalentId | ''>('')
const ruleForm = reactive({
  code: '',
  name: '',
  standard_work_minutes: 480,
  late_grace_minutes: 0,
  early_grace_minutes: 0,
  missing_card_policy: 'EXCEPTION',
  makeup_limit_monthly: 3,
  effective_from: '',
  effective_to: '',
  status: 'ACTIVE',
  version: undefined as number | undefined,
})

function openCreateRule() {
  editingRuleId.value = ''
  Object.assign(ruleForm, {
    code: '',
    name: '',
    standard_work_minutes: 480,
    late_grace_minutes: 0,
    early_grace_minutes: 0,
    missing_card_policy: 'EXCEPTION',
    makeup_limit_monthly: 3,
    effective_from: '',
    effective_to: '',
    status: 'ACTIVE',
    version: undefined,
  })
  ruleDialog.error = ''
  ruleDialog.visible = true
}

function openEditRule(row: TalentAttendanceRule) {
  editingRuleId.value = row.id
  Object.assign(ruleForm, {
    code: row.code,
    name: row.name,
    standard_work_minutes: row.standard_work_minutes,
    late_grace_minutes: row.late_grace_minutes,
    early_grace_minutes: row.early_grace_minutes,
    missing_card_policy: row.missing_card_policy,
    makeup_limit_monthly: row.makeup_limit_monthly,
    effective_from: row.effective_from ?? '',
    effective_to: row.effective_to ?? '',
    status: row.status,
    version: row.version,
  })
  ruleDialog.error = ''
  ruleDialog.visible = true
}

async function saveRule() {
  if (!ruleForm.code.trim() || !ruleForm.name.trim()) {
    ruleDialog.error = '请填写规则编码与名称'
    return
  }
  ruleDialog.saving = true
  ruleDialog.error = ''
  try {
    const body = {
      code: ruleForm.code.trim(),
      name: ruleForm.name.trim(),
      standard_work_minutes: ruleForm.standard_work_minutes,
      late_grace_minutes: ruleForm.late_grace_minutes,
      early_grace_minutes: ruleForm.early_grace_minutes,
      missing_card_policy: ruleForm.missing_card_policy,
      makeup_limit_monthly: ruleForm.makeup_limit_monthly,
      effective_from: ruleForm.effective_from || undefined,
      effective_to: ruleForm.effective_to || undefined,
      status: ruleForm.status,
      version: ruleForm.version,
    }
    if (editingRuleId.value === '') {
      await talentApi.attendance.createRule(body)
      ElMessage.success('考勤规则已创建')
    } else {
      await talentApi.attendance.updateRule(editingRuleId.value, body)
      ElMessage.success('考勤规则已更新')
    }
    ruleDialog.visible = false
    await loadRules()
  } catch (err) {
    ruleDialog.error = describeError(err)
  } finally {
    ruleDialog.saving = false
  }
}

async function removeRule(row: TalentAttendanceRule) {
  try {
    await ElMessageBox.confirm(`确认删除规则「${row.name}」？`, '删除规则', { type: 'warning' })
    await talentApi.attendance.deleteRule(row.id)
    ElMessage.success('考勤规则已删除')
    await loadRules()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

// ---------- 排班 ----------

const scheduleDialog = reactive({ visible: false, saving: false, error: '' })
const editingScheduleId = ref<TalentId | ''>('')
const scheduleForm = reactive({
  employee_id: '' as TalentId | '',
  shift_id: '' as TalentId | '',
  schedule_date: new Date().toISOString().slice(0, 10),
  remark: '',
  version: undefined as number | undefined,
})

function openCreateSchedule(date?: string) {
  editingScheduleId.value = ''
  Object.assign(scheduleForm, {
    employee_id: employees.value[0]?.id ?? '',
    shift_id: shifts.value[0]?.id ?? '',
    schedule_date: date ?? new Date().toISOString().slice(0, 10),
    remark: '',
    version: undefined,
  })
  scheduleDialog.error = ''
  scheduleDialog.visible = true
}

function openEditSchedule(row: TalentShiftAssignment) {
  editingScheduleId.value = row.id
  Object.assign(scheduleForm, {
    employee_id: row.employee_id,
    shift_id: row.shift_id,
    schedule_date: row.schedule_date,
    remark: row.remark ?? '',
    version: row.version,
  })
  scheduleDialog.error = ''
  scheduleDialog.visible = true
}

async function saveSchedule() {
  if (!scheduleForm.employee_id || !scheduleForm.shift_id || !scheduleForm.schedule_date) {
    scheduleDialog.error = '请选择员工、班次与排班日期'
    return
  }
  scheduleDialog.saving = true
  scheduleDialog.error = ''
  try {
    if (editingScheduleId.value === '') {
      await talentApi.attendance.createSchedule({
        employee_id: scheduleForm.employee_id,
        shift_id: scheduleForm.shift_id,
        schedule_date: scheduleForm.schedule_date,
        remark: scheduleForm.remark.trim() || undefined,
      })
      ElMessage.success('排班已创建')
    } else {
      await talentApi.attendance.updateSchedule(editingScheduleId.value, {
        shift_id: scheduleForm.shift_id,
        schedule_date: scheduleForm.schedule_date,
        remark: scheduleForm.remark.trim() || undefined,
        version: scheduleForm.version,
      })
      ElMessage.success('排班已更新')
    }
    scheduleDialog.visible = false
    await loadSchedules()
    await loadSummary()
  } catch (err) {
    scheduleDialog.error = describeError(err)
  } finally {
    scheduleDialog.saving = false
  }
}

async function removeSchedule(row: TalentShiftAssignment) {
  try {
    await ElMessageBox.confirm(
      `确认删除 ${row.employee_name || row.employee_id} 在 ${row.schedule_date} 的排班？`,
      '删除排班',
      { type: 'warning' },
    )
    await talentApi.attendance.deleteSchedule(row.id)
    ElMessage.success('排班已删除')
    await loadSchedules()
    await loadSummary()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') ElMessage.error(describeError(err))
  }
}

// ---------- 异常处理 ----------

const handleDialog = reactive({ visible: false, saving: false, error: '', id: '' as TalentId | '' })
const handleForm = reactive({ status: 'MAKEUP', note: '' })

function openHandle(row: TalentAttendanceRecord) {
  handleDialog.id = row.id
  Object.assign(handleForm, { status: 'MAKEUP', note: '' })
  handleDialog.error = ''
  handleDialog.visible = true
}

async function saveHandle() {
  handleDialog.saving = true
  handleDialog.error = ''
  try {
    await talentApi.attendance.handle(handleDialog.id, {
      status: handleForm.status,
      note: handleForm.note.trim() || undefined,
    })
    ElMessage.success('考勤异常已处理')
    handleDialog.visible = false
    await loadExceptions()
    await loadSummary()
  } catch (err) {
    handleDialog.error = describeError(err)
  } finally {
    handleDialog.saving = false
  }
}

onMounted(() => {
  void loadEmployees()
  refresh()
})
</script>

<template>
  <div>
    <PageHeader
      module="云才 Talent"
      title="考勤与假期"
      description="班次与规则维护、排班日历、考勤异常处理与月度汇总。"
    >
      <template #actions>
        <el-date-picker
          v-model="month"
          type="month"
          value-format="YYYY-MM"
          placeholder="选择月份"
          style="width: 150px"
          @change="changeMonth"
        />
        <el-button :loading="scheduleLoading || exceptionLoading || summaryLoading" @click="refresh">刷新</el-button>
      </template>
    </PageHeader>

    <el-tabs v-model="activeTab">
      <el-tab-pane label="排班日历" name="schedule">
        <div class="fl-toolbar">
          <el-select
            v-model="employeeFilter"
            placeholder="按员工筛选"
            clearable
            filterable
            style="width: 200px"
            @change="loadSchedules(); loadSummary()"
          >
            <el-option
              v-for="emp in employees"
              :key="String(emp.id)"
              :label="`${emp.name}（${emp.emp_no}）`"
              :value="emp.id"
            />
          </el-select>
          <el-button type="primary" @click="openCreateSchedule()">新增排班</el-button>
          <span class="fl-muted">{{ month }} 共 {{ schedules.length }} 条排班</span>
        </div>
        <el-alert v-if="scheduleError" type="error" :closable="false" show-icon :title="scheduleError" style="margin-bottom: 12px" />

        <el-card shadow="never" v-loading="scheduleLoading">
          <el-calendar v-model="calendarDate">
            <template #date-cell="{ data }">
              <div class="calendar-cell">
                <div class="calendar-day">{{ Number(data.day.slice(-2)) }}</div>
                <div
                  v-for="item in dayAssignments(data.day)"
                  :key="String(item.id)"
                  class="shift-chip"
                  :title="`${item.employee_name || item.employee_id} · ${item.shift_name || item.shift_code}`"
                >
                  {{ item.employee_name || item.employee_id }} · {{ item.shift_code || item.shift_name }}
                </div>
                <el-button link size="small" class="add-chip" @click.stop="openCreateSchedule(data.day)">+ 排班</el-button>
              </div>
            </template>
          </el-calendar>
        </el-card>

        <el-card shadow="never" style="margin-top: 16px">
          <template #header>本月排班明细</template>
          <el-table :data="schedules" border stripe size="small">
            <el-table-column prop="schedule_date" label="日期" width="120" />
            <el-table-column prop="employee_name" label="员工" min-width="120">
              <template #default="{ row }">{{ row.employee_name || row.employee_id }}</template>
            </el-table-column>
            <el-table-column prop="shift_name" label="班次" min-width="140">
              <template #default="{ row }">
                {{ row.shift_name || '-' }}
                <span class="fl-muted" v-if="row.shift_code">（{{ row.shift_code }}）</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'PLANNED' ? 'success' : 'info'">
                  {{ row.status === 'PLANNED' ? '已排班' : '已取消' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
            <el-table-column label="操作" width="130" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openEditSchedule(row)">编辑</el-button>
                <el-button link type="danger" @click="removeSchedule(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-if="!scheduleLoading && schedules.length === 0" description="本月暂无排班" />
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="班次维护" name="shifts">
        <div class="fl-toolbar">
          <el-button type="primary" @click="openCreateShift">新增班次</el-button>
          <span class="fl-muted">共 {{ shifts.length }} 个班次</span>
        </div>
        <el-alert v-if="shiftError" type="error" :closable="false" show-icon :title="shiftError" style="margin-bottom: 12px" />
        <el-table :data="shifts" v-loading="shiftLoading" border stripe size="small">
          <el-table-column prop="code" label="编码" width="120" />
          <el-table-column prop="name" label="名称" min-width="140" />
          <el-table-column prop="work_start" label="上班" width="90" />
          <el-table-column prop="work_end" label="下班" width="90" />
          <el-table-column label="跨天" width="80">
            <template #default="{ row }">{{ row.cross_day ? '是' : '否' }}</template>
          </el-table-column>
          <el-table-column prop="break_minutes" label="休息（分）" width="100" />
          <el-table-column prop="late_grace_minutes" label="迟到宽限" width="100" />
          <el-table-column prop="early_grace_minutes" label="早退宽限" width="100" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'info'">
                {{ row.status === 'ACTIVE' ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="130" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openEditShift(row)">编辑</el-button>
              <el-button link type="danger" @click="removeShift(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!shiftLoading && shifts.length === 0" description="尚未配置班次" />
      </el-tab-pane>

      <el-tab-pane label="规则维护" name="rules">
        <div class="fl-toolbar">
          <el-button type="primary" @click="openCreateRule">新增规则</el-button>
          <span class="fl-muted">共 {{ rules.length }} 条规则</span>
        </div>
        <el-alert v-if="ruleError" type="error" :closable="false" show-icon :title="ruleError" style="margin-bottom: 12px" />
        <el-table :data="rules" v-loading="ruleLoading" border stripe size="small">
          <el-table-column prop="code" label="编码" width="120" />
          <el-table-column prop="name" label="名称" min-width="140" />
          <el-table-column prop="standard_work_minutes" label="标准工时（分）" width="130" />
          <el-table-column label="缺卡策略" width="140">
            <template #default="{ row }">{{ label(missingPolicyLabels, row.missing_card_policy) }}</template>
          </el-table-column>
          <el-table-column prop="makeup_limit_monthly" label="月补卡上限" width="110" />
          <el-table-column label="生效区间" min-width="200">
            <template #default="{ row }">{{ row.effective_from || '不限' }} ~ {{ row.effective_to || '不限' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'info'">
                {{ row.status === 'ACTIVE' ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="130" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openEditRule(row)">编辑</el-button>
              <el-button link type="danger" @click="removeRule(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!ruleLoading && rules.length === 0" description="尚未配置考勤规则" />
      </el-tab-pane>

      <el-tab-pane label="异常处理" name="exceptions">
        <el-alert v-if="exceptionError" type="error" :closable="false" show-icon :title="exceptionError" style="margin-bottom: 12px" />
        <el-table :data="exceptions" v-loading="exceptionLoading" border stripe size="small">
          <el-table-column prop="work_date" label="日期" width="120" />
          <el-table-column prop="employee_id" label="员工ID" width="160" />
          <el-table-column label="应到/应退" min-width="180">
            <template #default="{ row }">
              {{ formatDateTime(row.scheduled_start) }} ~ {{ formatDateTime(row.scheduled_end) }}
            </template>
          </el-table-column>
          <el-table-column label="上班打卡" width="160">
            <template #default="{ row }">{{ formatDateTime(row.clock_in_at) }}</template>
          </el-table-column>
          <el-table-column label="下班打卡" width="160">
            <template #default="{ row }">{{ formatDateTime(row.clock_out_at) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="row.att_status === 'NORMAL' ? 'success' : 'warning'">
                {{ label(attStatusLabels, row.att_status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="late_minutes" label="迟到（分）" width="100" />
          <el-table-column prop="early_minutes" label="早退（分）" width="100" />
          <el-table-column prop="exception_note" label="处理说明" min-width="150" show-overflow-tooltip />
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openHandle(row)">处理</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!exceptionLoading && exceptions.length === 0" description="本月暂无考勤异常" />
        <el-pagination
          v-model:current-page="exceptionPage"
          :page-size="20"
          :total="exceptionTotal"
          layout="total, prev, pager, next"
          style="margin-top: 12px; justify-content: flex-end"
          @change="loadExceptions"
        />
      </el-tab-pane>

      <el-tab-pane label="月度汇总" name="summary">
        <div class="fl-toolbar">
          <el-select
            v-model="employeeFilter"
            placeholder="全部员工"
            clearable
            filterable
            style="width: 200px"
            @change="loadSummary"
          >
            <el-option
              v-for="emp in employees"
              :key="String(emp.id)"
              :label="`${emp.name}（${emp.emp_no}）`"
              :value="emp.id"
            />
          </el-select>
          <span class="fl-muted">{{ month }} 月度汇总</span>
        </div>
        <el-alert v-if="summaryError" type="error" :closable="false" show-icon :title="summaryError" style="margin-bottom: 12px" />
        <div v-loading="summaryLoading" class="stat-grid">
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">正常天数</div>
            <div class="stat-value">{{ summary?.normal_days ?? 0 }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">迟到天数</div>
            <div class="stat-value">{{ summary?.late_days ?? 0 }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">早退天数</div>
            <div class="stat-value">{{ summary?.early_days ?? 0 }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">迟到且早退</div>
            <div class="stat-value">{{ summary?.late_early_days ?? 0 }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">缺卡天数</div>
            <div class="stat-value">{{ summary?.missing_days ?? 0 }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">缺勤天数</div>
            <div class="stat-value">{{ summary?.absent_days ?? 0 }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">工时（小时）</div>
            <div class="stat-value">{{ hoursOf(summary?.work_minutes) }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">迟到（分钟）</div>
            <div class="stat-value">{{ summary?.late_minutes ?? 0 }}</div>
          </el-card>
          <el-card shadow="never" class="stat-card">
            <div class="stat-label">早退（分钟）</div>
            <div class="stat-value">{{ summary?.early_minutes ?? 0 }}</div>
          </el-card>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="shiftDialog.visible" :title="editingShiftId === '' ? '新增班次' : '编辑班次'" width="560px">
      <el-alert v-if="shiftDialog.error" type="error" :closable="false" show-icon :title="shiftDialog.error" style="margin-bottom: 12px" />
      <el-form label-width="110px">
        <el-form-item label="班次编码" required>
          <el-input v-model="shiftForm.code" maxlength="32" />
        </el-form-item>
        <el-form-item label="班次名称" required>
          <el-input v-model="shiftForm.name" maxlength="64" />
        </el-form-item>
        <el-form-item label="上班时间" required>
          <el-time-picker v-model="shiftForm.work_start" value-format="HH:mm" format="HH:mm" style="width: 100%" />
        </el-form-item>
        <el-form-item label="下班时间" required>
          <el-time-picker v-model="shiftForm.work_end" value-format="HH:mm" format="HH:mm" style="width: 100%" />
        </el-form-item>
        <el-form-item label="跨天班次">
          <el-switch v-model="shiftForm.cross_day" />
        </el-form-item>
        <el-form-item label="休息（分钟）">
          <el-input-number v-model="shiftForm.break_minutes" :min="0" :step="30" style="width: 100%" />
        </el-form-item>
        <el-form-item label="迟到宽限（分）">
          <el-input-number v-model="shiftForm.late_grace_minutes" :min="0" :step="5" style="width: 100%" />
        </el-form-item>
        <el-form-item label="早退宽限（分）">
          <el-input-number v-model="shiftForm.early_grace_minutes" :min="0" :step="5" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="shiftForm.status" style="width: 100%">
            <el-option label="启用" value="ACTIVE" />
            <el-option label="停用" value="INACTIVE" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="shiftDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="shiftDialog.saving" @click="saveShift">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="ruleDialog.visible" :title="editingRuleId === '' ? '新增规则' : '编辑规则'" width="560px">
      <el-alert v-if="ruleDialog.error" type="error" :closable="false" show-icon :title="ruleDialog.error" style="margin-bottom: 12px" />
      <el-form label-width="120px">
        <el-form-item label="规则编码" required>
          <el-input v-model="ruleForm.code" maxlength="32" />
        </el-form-item>
        <el-form-item label="规则名称" required>
          <el-input v-model="ruleForm.name" maxlength="64" />
        </el-form-item>
        <el-form-item label="标准工时（分）">
          <el-input-number v-model="ruleForm.standard_work_minutes" :min="1" :step="30" style="width: 100%" />
        </el-form-item>
        <el-form-item label="迟到宽限（分）">
          <el-input-number v-model="ruleForm.late_grace_minutes" :min="0" :step="5" style="width: 100%" />
        </el-form-item>
        <el-form-item label="早退宽限（分）">
          <el-input-number v-model="ruleForm.early_grace_minutes" :min="0" :step="5" style="width: 100%" />
        </el-form-item>
        <el-form-item label="缺卡策略">
          <el-select v-model="ruleForm.missing_card_policy" style="width: 100%">
            <el-option label="记异常（缺卡）" value="EXCEPTION" />
            <el-option label="记缺勤" value="ABSENT" />
          </el-select>
        </el-form-item>
        <el-form-item label="月补卡上限">
          <el-input-number v-model="ruleForm.makeup_limit_monthly" :min="0" :step="1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="生效日期">
          <el-date-picker v-model="ruleForm.effective_from" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="失效日期">
          <el-date-picker v-model="ruleForm.effective_to" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="ruleForm.status" style="width: 100%">
            <el-option label="启用" value="ACTIVE" />
            <el-option label="停用" value="INACTIVE" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="ruleDialog.saving" @click="saveRule">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="scheduleDialog.visible" :title="editingScheduleId === '' ? '新增排班' : '编辑排班'" width="520px">
      <el-alert v-if="scheduleDialog.error" type="error" :closable="false" show-icon :title="scheduleDialog.error" style="margin-bottom: 12px" />
      <el-form label-width="90px">
        <el-form-item label="员工" required>
          <el-select
            v-model="scheduleForm.employee_id"
            filterable
            placeholder="选择员工"
            style="width: 100%"
            :disabled="editingScheduleId !== ''"
          >
            <el-option
              v-for="emp in employees"
              :key="String(emp.id)"
              :label="`${emp.name}（${emp.emp_no}）`"
              :value="emp.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="班次" required>
          <el-select v-model="scheduleForm.shift_id" placeholder="选择班次" style="width: 100%">
            <el-option
              v-for="shift in shifts"
              :key="String(shift.id)"
              :label="`${shift.name}（${shift.work_start}-${shift.work_end}）`"
              :value="shift.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="排班日期" required>
          <el-date-picker v-model="scheduleForm.schedule_date" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="scheduleForm.remark" type="textarea" :rows="2" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="scheduleDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="scheduleDialog.saving" @click="saveSchedule">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="handleDialog.visible" title="处理考勤异常" width="480px">
      <el-alert v-if="handleDialog.error" type="error" :closable="false" show-icon :title="handleDialog.error" style="margin-bottom: 12px" />
      <el-form label-width="90px">
        <el-form-item label="处理结果">
          <el-select v-model="handleForm.status" style="width: 100%">
            <el-option label="正常" value="NORMAL" />
            <el-option label="补卡" value="MAKEUP" />
            <el-option label="缺卡" value="MISSING" />
            <el-option label="缺勤" value="ABSENT" />
          </el-select>
        </el-form-item>
        <el-form-item label="处理说明">
          <el-input v-model="handleForm.note" type="textarea" :rows="3" maxlength="300" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="handleDialog.saving" @click="saveHandle">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.calendar-cell {
  min-height: 76px;
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.calendar-day {
  font-size: 12px;
  color: var(--fl-color-text-secondary);
}
.shift-chip {
  font-size: 12px;
  line-height: 18px;
  padding: 0 4px;
  border-radius: 4px;
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.add-chip {
  align-self: flex-start;
  font-size: 12px;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
}
.stat-card {
  text-align: center;
}
.stat-label {
  color: var(--fl-color-text-secondary);
  font-size: 12px;
  margin-bottom: 6px;
}
.stat-value {
  font-size: 22px;
  font-weight: 600;
}
</style>
