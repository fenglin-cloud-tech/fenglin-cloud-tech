<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu } from '../../composables'
import {
  EDU_PERMISSIONS,
  PERIOD_LABELS,
  WEEK_PATTERNS,
  WEEKDAY_LABELS,
  optionLabel
} from '../../constants'
import { termIndex } from '../../format'
import { scheduleActionState, schedulePublishState } from '../../permissions'

const edu = useEdu()
const canSchedule = computed(() => edu.can(EDU_PERMISSIONS.ACADEMIC_SCHEDULE))

const filters = reactive({ classId: '', teacherId: '', week: 1 })
const state = reactive({
  loading: false,
  error: '',
  schedules: [],
  classes: []
})
const detail = reactive({ open: false, item: null })
const createDialog = reactive({ open: false, busy: false, error: '', checking: false, conflicts: [], suggestions: [] })
const form = reactive({})
const adjustDialog = reactive({ open: false, busy: false, error: '', item: null })
const adjustForm = reactive({})
const substituteDialog = reactive({ open: false, busy: false, error: '', item: null })
const substituteForm = reactive({ teacherId: '', reason: '' })
const cancelDialog = reactive({ open: false, busy: false, error: '', item: null, reason: '' })

const periodRows = [1, 3, 5, 7]
const weekdays = [1, 2, 3, 4, 5]

const termClosed = computed(() => {
  const current = termIndex(edu.meta.currentTerm)
  const target = termIndex(edu.filters.term)
  return current !== null && target !== null && target < current
})

const campusSchedules = computed(() => state.schedules.filter(item =>
  !edu.filters.campusId || item.campusId === edu.filters.campusId
))
const visibleSchedules = computed(() => campusSchedules.value.filter(item => {
  const week = Number(filters.week)
  if (week < Number(item.weekStart) || week > Number(item.weekEnd)) {
    return false
  }
  if (item.weekPattern === 'ODD') {
    return week % 2 === 1
  }
  if (item.weekPattern === 'EVEN') {
    return week % 2 === 0
  }
  return true
}))
const stats = computed(() => ({
  total: campusSchedules.value.length,
  published: campusSchedules.value.filter(item => item.status === 'PUBLISHED').length,
  conflict: campusSchedules.value.filter(item => item.conflictStatus === 'DETECTED' && item.status !== 'CANCELLED').length,
  skipped: campusSchedules.value.filter(item => item.conflictStatus === 'SKIPPED_EAM_UNAVAILABLE' && item.status !== 'CANCELLED').length
}))
const conflicts = computed(() => campusSchedules.value.filter(item =>
  item.conflictStatus === 'DETECTED' && item.status !== 'CANCELLED' && !item.supersededBy
))
const skipped = computed(() => campusSchedules.value.filter(item =>
  item.conflictStatus === 'SKIPPED_EAM_UNAVAILABLE' && item.status !== 'CANCELLED' && !item.supersededBy
))
const publishGate = computed(() => schedulePublishState(
  campusSchedules.value.filter(item => item.status !== 'CANCELLED' && !item.supersededBy),
  edu.can,
  termClosed.value
))

function chipsAt(weekday, periodStart) {
  return visibleSchedules.value.filter(item =>
    Number(item.weekday) === weekday
    && Number(item.periodStart) >= periodStart
    && Number(item.periodStart) <= periodStart + 1
    && item.status !== 'CANCELLED'
  )
}

function chipClass(item) {
  if (item.status === 'ADJUSTED') {
    return 'is-adjusted'
  }
  if (item.conflictStatus === 'DETECTED') {
    return 'is-conflict'
  }
  if (item.conflictStatus === 'SKIPPED_EAM_UNAVAILABLE') {
    return 'is-skipped'
  }
  return ''
}

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [schedules, classes] = await Promise.all([
      edu.api.schedules({
        term: edu.filters.term,
        classId: filters.classId,
        teacherId: filters.teacherId,
        size: 100
      }),
      edu.api.classes({ term: edu.filters.term, size: 100 })
    ])
    state.schedules = schedules.items
    state.classes = classes.items
    edu.absorb({ schedules: schedules.items, classes: classes.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function resetForm() {
  const klass = state.classes.find(item => item.classId === filters.classId)
    || state.classes.find(item => item.classType === 'TEACHING')
  Object.assign(form, {
    term: edu.filters.term,
    classId: klass?.classId || '',
    teacherId: klass?.teacherId || edu.meta.teachers[0]?.value || '',
    weekday: 1,
    periodStart: 1,
    periodEnd: 2,
    weekStart: 1,
    weekEnd: 16,
    weekPattern: 'ALL',
    roomId: '',
    roomText: '',
    reason: ''
  })
  createDialog.conflicts = []
  createDialog.suggestions = []
  createDialog.error = ''
}

function openCreate() {
  resetForm()
  createDialog.open = true
}

function changeClass() {
  const klass = state.classes.find(item => item.classId === form.classId)
  if (klass) {
    form.teacherId = klass.teacherId || form.teacherId
    const room = edu.meta.rooms.find(item => item.value === form.roomId)
    if (room) {
      form.roomText = room.label
    }
  }
}

function changePeriodStart() {
  form.periodEnd = Math.min(12, Number(form.periodStart) + 1)
}

function payloadOf() {
  return {
    term: form.term,
    classId: form.classId,
    teacherId: form.teacherId,
    weekday: Number(form.weekday),
    periodStart: Number(form.periodStart),
    periodEnd: Number(form.periodEnd),
    weekStart: Number(form.weekStart),
    weekEnd: Number(form.weekEnd),
    weekPattern: form.weekPattern,
    roomId: form.roomId,
    roomText: form.roomText
  }
}

async function checkConflicts() {
  createDialog.checking = true
  createDialog.error = ''
  createDialog.conflicts = []
  createDialog.suggestions = []
  try {
    const result = await edu.api.checkScheduleConflicts(payloadOf())
    createDialog.conflicts = result.conflicts || []
    createDialog.suggestions = result.suggestions || []
    edu.notify(result.hasConflict ? `检测到 ${result.conflicts.length} 处冲突` : '预检通过，无冲突', result.hasConflict ? 'error' : 'ok')
  } catch (error) {
    createDialog.error = edu.describeError(error)
  } finally {
    createDialog.checking = false
  }
}

async function submitCreate() {
  if (!form.classId || !form.teacherId) {
    createDialog.error = '请选择教学班与任课教师'
    return
  }
  createDialog.busy = true
  createDialog.error = ''
  createDialog.conflicts = []
  try {
    const created = await edu.api.createSchedule(payloadOf())
    edu.notify(`排课已创建：${created.courseName} ${WEEKDAY_LABELS[created.weekday - 1]} 第 ${created.periodStart}-${created.periodEnd} 节`)
    createDialog.open = false
    await load()
  } catch (error) {
    createDialog.error = edu.describeError(error)
    createDialog.conflicts = error.data?.conflicts || []
    createDialog.suggestions = error.data?.suggestions || []
  } finally {
    createDialog.busy = false
  }
}

function openDetail(item) {
  detail.item = item
  detail.open = true
}

function openAdjust(item) {
  detail.open = false
  adjustDialog.item = item
  adjustDialog.error = ''
  Object.assign(adjustForm, {
    weekday: item.weekday,
    periodStart: item.periodStart,
    periodEnd: item.periodEnd,
    weekStart: item.weekStart,
    weekEnd: item.weekEnd,
    weekPattern: item.weekPattern,
    roomId: item.roomId,
    roomText: item.roomText || item.roomName,
    reason: ''
  })
  adjustDialog.open = true
}

function openSubstitute(item) {
  detail.open = false
  substituteDialog.item = item
  substituteDialog.error = ''
  Object.assign(substituteForm, {
    teacherId: edu.meta.teachers.find(teacher => teacher.value !== item.teacherId)?.value || '',
    reason: ''
  })
  substituteDialog.open = true
}

function openCancel(item) {
  detail.open = false
  cancelDialog.item = item
  cancelDialog.reason = ''
  cancelDialog.error = ''
  cancelDialog.open = true
}

async function submitAdjust() {
  if (!adjustForm.reason) {
    adjustDialog.error = '调课必须填写原因'
    return
  }
  adjustDialog.busy = true
  adjustDialog.error = ''
  try {
    await edu.api.adjustSchedule(adjustDialog.item.scheduleId, {
      ...adjustForm,
      weekday: Number(adjustForm.weekday),
      periodStart: Number(adjustForm.periodStart),
      periodEnd: Number(adjustForm.periodEnd),
      weekStart: Number(adjustForm.weekStart),
      weekEnd: Number(adjustForm.weekEnd),
      reason: adjustForm.reason
    })
    edu.notify('调课成功，原记录标记为已调课并生成新记录')
    adjustDialog.open = false
    await load()
  } catch (error) {
    adjustDialog.error = edu.describeError(error)
  } finally {
    adjustDialog.busy = false
  }
}

async function submitSubstitute() {
  if (!substituteForm.teacherId || !substituteForm.reason) {
    substituteDialog.error = '请选择代课教师并填写原因'
    return
  }
  substituteDialog.busy = true
  substituteDialog.error = ''
  try {
    await edu.api.substituteSchedule(substituteDialog.item.scheduleId, substituteForm)
    edu.notify('代课已安排，生成新的课表记录')
    substituteDialog.open = false
    await load()
  } catch (error) {
    substituteDialog.error = edu.describeError(error)
  } finally {
    substituteDialog.busy = false
  }
}

async function submitCancel() {
  if (!cancelDialog.reason) {
    cancelDialog.error = '停课必须填写原因'
    return
  }
  cancelDialog.busy = true
  cancelDialog.error = ''
  try {
    await edu.api.cancelSchedule(cancelDialog.item.scheduleId, cancelDialog.reason)
    edu.notify('该排课已停课')
    cancelDialog.open = false
    await load()
  } catch (error) {
    cancelDialog.error = edu.describeError(error)
  } finally {
    cancelDialog.busy = false
  }
}

async function publish() {
  if (!publishGate.value.allowed) {
    edu.notify(publishGate.value.reason, 'error')
    return
  }
  try {
    const result = await edu.api.publishSchedules({
      term: edu.filters.term,
      campusId: edu.filters.campusId,
      classIds: filters.classId ? [filters.classId] : []
    })
    edu.notify(`课表已发布：${result.classCount} 个班级 / ${result.scheduleCount} 条排课`)
    await load()
  } catch (error) {
    const blocked = error.data?.blocked?.length
    edu.notify(`${edu.describeError(error)}${blocked ? `；拦截 ${blocked} 条冲突排课` : ''}`, 'error')
  }
}

function resetFilters() {
  filters.classId = ''
  filters.teacherId = ''
  load()
}

onMounted(load)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="排课记录" :value="stats.total" hint="当前学期与筛选" />
      <StatTile label="已发布" :value="stats.published" hint="学生课表可见" />
      <StatTile label="待解决冲突" :value="stats.conflict" hint="发布门禁" tone="accent" />
      <StatTile label="教室未校验" :value="stats.skipped" hint="EAM 不可用降级" tone="brass" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>教学班</label>
        <select v-model="filters.classId" class="edu-select" @change="load">
          <option value="">全部班级</option>
          <option v-for="item in state.classes.filter(entry => entry.classType === 'TEACHING')" :key="item.classId" :value="item.classId">
            {{ item.className }}
          </option>
        </select>
      </div>
      <div class="edu-field">
        <label>任课教师</label>
        <select v-model="filters.teacherId" class="edu-select" @change="load">
          <option value="">全部教师</option>
          <option v-for="item in edu.meta.teachers" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>教学周</label>
        <select v-model="filters.week" class="edu-select">
          <option v-for="week in 20" :key="week" :value="week">第 {{ week }} 周</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" @click="resetFilters">重置</button>
      <button class="edu-btn is-ghost" type="button" :disabled="!publishGate.allowed" :title="publishGate.reason" @click="publish">
        发布课表
      </button>
      <button v-if="canSchedule" class="edu-btn is-primary" type="button" @click="openCreate">新增排课</button>
    </div>

    <div v-if="termClosed" class="edu-note is-warn">
      当前选择的学期早于系统当前学期，课表按历史只读处理，调整与停课被禁用。
    </div>
    <div v-if="!publishGate.allowed && publishGate.visible" class="edu-note is-warn">
      发布被门禁拦截：{{ publishGate.reason }}。解决冲突后可再次发布。
    </div>
    <div v-else-if="publishGate.warning" class="edu-note" style="margin-bottom: 12px;">{{ publishGate.warning }}</div>
    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div>
          <h2>{{ edu.filters.term }} · 第 {{ filters.week }} 周课表</h2>
          <p>星期 × 节次周课表；教师、班级、教室三唯一冲突检测</p>
        </div>
        <div class="edu-actions">
          <span v-if="filters.classId" class="edu-tag is-pine">班级视图</span>
          <span v-else-if="filters.teacherId" class="edu-tag is-pine">教师视图</span>
          <span v-else class="edu-tag">全部排课</span>
          <button class="edu-btn is-ghost is-small" type="button" :disabled="state.loading" @click="load">刷新</button>
        </div>
      </div>
      <div class="edu-card-body">
        <div v-if="state.loading" class="edu-loading"><span class="edu-spin"></span>加载课表…</div>
        <div v-else class="edu-schedule-scroll">
          <div class="edu-schedule">
            <div class="edu-schedule-cell is-head">节次</div>
            <div v-for="day in weekdays" :key="`head-${day}`" class="edu-schedule-cell is-head">
              {{ WEEKDAY_LABELS[day - 1] }}
            </div>
            <template v-for="period in periodRows" :key="`row-${period}`">
              <div class="edu-schedule-cell is-period">
                <div>
                  {{ PERIOD_LABELS[period - 1] }}<br />
                  <span style="font-size: 9px;">{{ period }}-{{ period + 1 }}</span>
                </div>
              </div>
              <div v-for="day in weekdays" :key="`cell-${period}-${day}`" class="edu-schedule-cell">
                <button
                  v-for="item in chipsAt(day, period)"
                  :key="item.scheduleId"
                  type="button"
                  class="edu-schedule-chip"
                  :class="chipClass(item)"
                  @click="openDetail(item)"
                >
                  <strong>{{ item.courseName }}</strong>
                  <span>{{ item.className }}</span>
                  <span>{{ item.teacherName }} · {{ item.roomName || item.roomText || '教室待定' }}</span>
                  <em v-if="item.conflictStatus === 'DETECTED'">冲突待解决</em>
                  <em v-else-if="item.conflictStatus === 'SKIPPED_EAM_UNAVAILABLE'">教室未校验</em>
                  <em v-else-if="item.status === 'ADJUSTED'">已调课</em>
                  <em v-else>{{ optionLabel(WEEK_PATTERNS, item.weekPattern) }} · {{ item.periodStart }}-{{ item.periodEnd }} 节</em>
                </button>
              </div>
            </template>
          </div>
        </div>
        <div class="edu-legend">
          <span><i></i>正常</span>
          <span><i class="is-conflict"></i>冲突</span>
          <span><i class="is-skipped"></i>教室未校验</span>
          <span><i class="is-adjusted"></i>已调课</span>
        </div>
      </div>
    </section>

    <div class="edu-grid-main">
      <section class="edu-card">
        <div class="edu-card-head">
          <div><h2>冲突与门禁</h2><p>冲突未解决时发布被拦截；EAM 不可用为降级告警</p></div>
          <span class="edu-tag" :class="conflicts.length ? 'is-accent' : 'is-pine'">{{ conflicts.length }} 冲突</span>
        </div>
        <div class="edu-card-body">
          <div v-if="!conflicts.length && !skipped.length" class="edu-note is-ok">
            当前筛选范围内没有冲突，可发布课表。
          </div>
          <div v-else class="edu-stack" style="gap: 8px;">
            <div v-for="item in conflicts" :key="item.scheduleId" class="edu-note is-danger">
              <div>
                <strong>{{ item.courseName }} · {{ item.teacherName }}</strong><br />
                {{ WEEKDAY_LABELS[item.weekday - 1] }} 第 {{ item.periodStart }}-{{ item.periodEnd }} 节，
                教师 / 班级 / 教室存在重叠；{{ item.roomName || '教室待定' }}。
                <button class="edu-link" type="button" @click="openDetail(item)">查看并处理</button>
              </div>
            </div>
            <div v-for="item in skipped" :key="item.scheduleId" class="edu-note is-warn">
              <div>
                <strong>{{ item.courseName }}</strong> · 教室「{{ item.roomText || '待定' }}」未在 EAM 校验，
                发布后需人工确认占用。
              </div>
            </div>
          </div>
        </div>
      </section>

      <aside class="edu-card">
        <div class="edu-card-head"><div><h3>排课口径</h3><p>三唯一与发布门禁</p></div></div>
        <div class="edu-card-body">
          <div class="edu-deflist">
            <div class="edu-deflist-row"><span>教师唯一</span><strong>同周次同节次不可重复</strong></div>
            <div class="edu-deflist-row"><span>班级唯一</span><strong>同周次同节次不可重复</strong></div>
            <div class="edu-deflist-row"><span>教室唯一</span><strong>EAM 可用时强校验</strong></div>
            <div class="edu-deflist-row"><span>调课</span><strong>原记录保留并指向新记录</strong></div>
            <div class="edu-deflist-row"><span>发布</span><strong>存在冲突时整体拒绝</strong></div>
          </div>
          <div class="edu-hint" style="margin-top: 10px;">
            学期、周次、教师与教室选项均来自主数据或当前排课数据，不在页面写死。
          </div>
        </div>
      </aside>
    </div>

    <ModalDialog
      :open="detail.open"
      title="排课详情"
      :subtitle="detail.item?.scheduleNo || ''"
      width="620px"
      hide-footer
      @close="detail.open = false"
    >
      <template v-if="detail.item">
        <div class="edu-detail-head">
          <div>
            <div class="edu-detail-title">{{ detail.item.courseName }}</div>
            <div class="edu-detail-sub">{{ detail.item.className }} · {{ detail.item.teacherName }}</div>
          </div>
          <StatusPill :status="detail.item.conflictStatus === 'DETECTED' ? 'DETECTED' : detail.item.status" />
        </div>
        <dl class="edu-kv">
          <dt>时间</dt><dd>{{ WEEKDAY_LABELS[detail.item.weekday - 1] }} 第 {{ detail.item.periodStart }}-{{ detail.item.periodEnd }} 节</dd>
          <dt>周次</dt><dd>{{ detail.item.weekStart }}-{{ detail.item.weekEnd }} 周 · {{ optionLabel(WEEK_PATTERNS, detail.item.weekPattern) }}</dd>
          <dt>教室</dt><dd>{{ detail.item.roomName || detail.item.roomText || '待定' }}</dd>
          <dt>校区</dt><dd>{{ edu.meta.campuses.find(item => item.value === detail.item.campusId)?.label || detail.item.campusId }}</dd>
          <dt>状态</dt><dd>{{ detail.item.status }}</dd>
          <dt>冲突</dt><dd>{{ detail.item.conflictStatus }}</dd>
          <dt v-if="detail.item.adjustReason">调课原因</dt><dd v-if="detail.item.adjustReason">{{ detail.item.adjustReason }}</dd>
        </dl>
        <div class="edu-drawer-actions">
          <button
            v-if="scheduleActionState(detail.item, edu.can, termClosed).adjust.allowed"
            class="edu-btn is-primary is-small"
            type="button"
            @click="openAdjust(detail.item)"
          >调课</button>
          <button
            v-if="scheduleActionState(detail.item, edu.can, termClosed).substitute.allowed"
            class="edu-btn is-ghost is-small"
            type="button"
            @click="openSubstitute(detail.item)"
          >代课</button>
          <button
            v-if="scheduleActionState(detail.item, edu.can, termClosed).cancel.allowed"
            class="edu-btn is-danger is-small"
            type="button"
            @click="openCancel(detail.item)"
          >停课</button>
          <span v-if="!canSchedule" class="edu-hint">缺少权限 edu:academic:schedule</span>
        </div>
      </template>
    </ModalDialog>

    <ModalDialog
      :open="createDialog.open"
      title="新增排课"
      subtitle="提交前后端均做冲突检测；冲突时不落库并返回候选时段。"
      width="760px"
      :busy="createDialog.busy"
      confirm-text="提交排课"
      @close="createDialog.open = false"
      @confirm="submitCreate"
    >
      <div v-if="createDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ createDialog.error }}</div>
      <div v-if="createDialog.conflicts.length" class="edu-note is-danger" style="margin-bottom: 12px;">
        <div>
          <strong>检测到 {{ createDialog.conflicts.length }} 处冲突：</strong>
          <span v-for="(item, index) in createDialog.conflicts" :key="index">
            {{ item.detail }}；
          </span>
          <template v-if="createDialog.suggestions.length">
            <br />建议时段：
            <span v-for="item in createDialog.suggestions" :key="`${item.weekday}-${item.periodStart}`">
              {{ WEEKDAY_LABELS[item.weekday - 1] }} 第 {{ item.periodStart }}-{{ item.periodEnd }} 节；
            </span>
          </template>
        </div>
      </div>
      <div class="edu-form-grid">
        <div class="edu-field is-span-2">
          <label>教学班 <span class="edu-required">*</span></label>
          <select v-model="form.classId" class="edu-select" @change="changeClass">
            <option value="">请选择教学班</option>
            <option v-for="item in state.classes.filter(entry => entry.classType === 'TEACHING')" :key="item.classId" :value="item.classId">
              {{ item.className }} · {{ item.teacherName || '教师待定' }}
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>任课教师 <span class="edu-required">*</span></label>
          <select v-model="form.teacherId" class="edu-select">
            <option v-for="item in edu.meta.teachers" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>星期</label>
          <select v-model.number="form.weekday" class="edu-select">
            <option v-for="day in 7" :key="day" :value="day">{{ WEEKDAY_LABELS[day - 1] }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>开始节次</label>
          <select v-model.number="form.periodStart" class="edu-select" @change="changePeriodStart">
            <option v-for="period in 12" :key="period" :value="period">{{ PERIOD_LABELS[period - 1] }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>结束节次</label>
          <select v-model.number="form.periodEnd" class="edu-select">
            <option v-for="period in 12" :key="period" :value="period">{{ PERIOD_LABELS[period - 1] }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>起始周</label>
          <input v-model.number="form.weekStart" class="edu-input" type="number" min="1" max="30" />
        </div>
        <div class="edu-field">
          <label>结束周</label>
          <input v-model.number="form.weekEnd" class="edu-input" type="number" min="1" max="30" />
        </div>
        <div class="edu-field">
          <label>周次模式</label>
          <select v-model="form.weekPattern" class="edu-select">
            <option v-for="item in WEEK_PATTERNS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>教室（EAM）</label>
          <select v-model="form.roomId" class="edu-select" @change="form.roomText = edu.meta.rooms.find(item => item.value === form.roomId)?.label || form.roomText">
            <option value="">待定 / 文字填写</option>
            <option v-for="item in edu.meta.rooms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field is-span-2">
          <label>教室文字</label>
          <input v-model="form.roomText" class="edu-input" placeholder="EAM 不可用时填写，页面会标注未校验" />
        </div>
      </div>
      <div class="edu-actions" style="margin-top: 10px;">
        <button class="edu-btn is-ghost is-small" type="button" :disabled="createDialog.checking" @click="checkConflicts">
          {{ createDialog.checking ? '预检中…' : '冲突预检' }}
        </button>
        <span class="edu-hint">预检不落库，可直接提交；提交时服务端再次检测。</span>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="adjustDialog.open"
      title="调课"
      :subtitle="adjustDialog.item?.courseName || ''"
      width="640px"
      :busy="adjustDialog.busy"
      confirm-text="确认调课"
      @close="adjustDialog.open = false"
      @confirm="submitAdjust"
    >
      <div v-if="adjustDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ adjustDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>星期</label>
          <select v-model.number="adjustForm.weekday" class="edu-select">
            <option v-for="day in 7" :key="day" :value="day">{{ WEEKDAY_LABELS[day - 1] }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>教室</label>
          <select v-model="adjustForm.roomId" class="edu-select" @change="adjustForm.roomText = edu.meta.rooms.find(item => item.value === adjustForm.roomId)?.label || adjustForm.roomText">
            <option value="">待定</option>
            <option v-for="item in edu.meta.rooms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>开始节次</label>
          <select v-model.number="adjustForm.periodStart" class="edu-select">
            <option v-for="period in 12" :key="period" :value="period">{{ PERIOD_LABELS[period - 1] }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>结束节次</label>
          <select v-model.number="adjustForm.periodEnd" class="edu-select">
            <option v-for="period in 12" :key="period" :value="period">{{ PERIOD_LABELS[period - 1] }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>起始周</label>
          <input v-model.number="adjustForm.weekStart" class="edu-input" type="number" min="1" />
        </div>
        <div class="edu-field">
          <label>结束周</label>
          <input v-model.number="adjustForm.weekEnd" class="edu-input" type="number" min="1" />
        </div>
        <div class="edu-field">
          <label>周次模式</label>
          <select v-model="adjustForm.weekPattern" class="edu-select">
            <option v-for="item in WEEK_PATTERNS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field is-span-2">
          <label>调课原因 <span class="edu-required">*</span></label>
          <textarea v-model="adjustForm.reason" class="edu-textarea" maxlength="200"></textarea>
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="substituteDialog.open"
      title="安排代课"
      :subtitle="substituteDialog.item?.courseName || ''"
      width="500px"
      :busy="substituteDialog.busy"
      confirm-text="确认代课"
      @close="substituteDialog.open = false"
      @confirm="submitSubstitute"
    >
      <div v-if="substituteDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ substituteDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field is-span-2">
          <label>代课教师</label>
          <select v-model="substituteForm.teacherId" class="edu-select">
            <option v-for="item in edu.meta.teachers" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field is-span-2">
          <label>代课原因 <span class="edu-required">*</span></label>
          <textarea v-model="substituteForm.reason" class="edu-textarea" maxlength="200"></textarea>
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="cancelDialog.open"
      title="停课"
      :subtitle="cancelDialog.item?.courseName || ''"
      width="480px"
      :busy="cancelDialog.busy"
      confirm-text="确认停课"
      @close="cancelDialog.open = false"
      @confirm="submitCancel"
    >
      <div v-if="cancelDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ cancelDialog.error }}</div>
      <div class="edu-field">
        <label>停课原因 <span class="edu-required">*</span></label>
        <textarea v-model="cancelDialog.reason" class="edu-textarea" maxlength="200"></textarea>
      </div>
    </ModalDialog>
  </div>
</template>
