<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, dateLocal } from '../../composables'
import { dateText } from '../../format'
import {
  ADMISSION_EXAM_TYPES,
  EDU_PERMISSIONS,
  optionLabel
} from '../../constants'
import { applicationActionState } from '../../permissions'

const edu = useEdu()
const canWrite = computed(() => edu.can(EDU_PERMISSIONS.ADMISSION_WRITE))

const state = reactive({
  loading: false,
  error: '',
  applications: [],
  plans: [],
  sessions: []
})
const createDialog = reactive({ open: false, busy: false, error: '' })
const form = reactive({})
const scoreDialog = reactive({ open: false, busy: false, error: '', item: null })
const scoreForm = reactive({ examScore: 0, interviewScore: 0, remark: '' })

const candidates = computed(() => state.applications.filter(item =>
  ['REVIEW_PASSED', 'EXAM_SCHEDULED', 'OFFERED', 'CONFIRMED', 'CHECKED_IN'].includes(item.status)
))
const stats = computed(() => ({
  scheduled: state.applications.filter(item => item.status === 'EXAM_SCHEDULED').length,
  scored: state.applications.filter(item => item.totalScore !== null && item.totalScore !== undefined).length,
  qualified: state.applications.filter(item => item.qualified).length,
  sessions: state.sessions.length
}))

const columns = [
  { key: 'applicantName', label: '考生' },
  { key: 'applicationNo', label: '报名号', width: '142px' },
  { key: 'firstChoiceMajor', label: '志愿', width: '128px' },
  { key: 'status', label: '报名状态', width: '104px' },
  { key: 'examScore', label: '笔试', width: '64px', align: 'right', mono: true },
  { key: 'interviewScore', label: '面试', width: '64px', align: 'right', mono: true },
  { key: 'totalScore', label: '总分', width: '64px', align: 'right', mono: true },
  { key: 'qualified', label: '入围', width: '64px' },
  { key: 'actions', label: '操作', width: '96px' }
]

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [applications, plans] = await Promise.all([
      edu.api.applications({ size: 100 }),
      edu.api.admissionPlans({ size: 100 })
    ])
    state.applications = applications.items
    state.plans = plans.items
    edu.absorb({ applications: applications.items, plans: plans.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function resetForm() {
  const plan = state.plans.find(item => item.status === 'PUBLISHED')
  Object.assign(form, {
    planId: plan?.planId || '',
    campusId: plan?.campusId || edu.filters.campusId || edu.meta.campuses[0]?.value || '',
    examType: 'WRITTEN',
    examDate: dateLocal(7),
    startTime: '09:00',
    endTime: '11:00',
    venueRoomId: '',
    venueText: '',
    capacity: 60,
    invigilatorIds: []
  })
}

function openCreate() {
  resetForm()
  createDialog.error = ''
  createDialog.open = true
}

function changeRoom() {
  const room = edu.meta.rooms.find(item => item.value === form.venueRoomId)
  if (room) {
    form.venueText = room.label
    form.capacity = edu.meta.rooms.find(item => item.value === form.venueRoomId)?.capacity || form.capacity
  }
}

function changePlan() {
  const plan = state.plans.find(item => item.planId === form.planId)
  if (plan) {
    form.campusId = plan.campusId
  }
}

function toggleInvigilator(id) {
  const list = form.invigilatorIds
  const index = list.indexOf(id)
  if (index >= 0) {
    list.splice(index, 1)
  } else {
    list.push(id)
  }
}

async function submitCreate() {
  const required = ['planId', 'campusId', 'examType', 'examDate', 'startTime', 'endTime', 'venueText', 'capacity']
  const missing = required.filter(key => !form[key])
  if (missing.length) {
    createDialog.error = `请填写：${missing.join('、')}`
    return
  }
  createDialog.busy = true
  createDialog.error = ''
  try {
    const created = await edu.api.createAdmissionExam({
      ...form,
      capacity: Number(form.capacity),
      invigilatorIds: [...form.invigilatorIds]
    })
    state.sessions.unshift(created)
    edu.notify(`考试场次 ${created.examNo} 已创建，可发布准考证`)
    createDialog.open = false
  } catch (error) {
    createDialog.error = edu.describeError(error)
  } finally {
    createDialog.busy = false
  }
}

async function publishSession(session) {
  try {
    const updated = await edu.api.publishAdmissionExam(session.examId)
    Object.assign(session, updated)
    edu.notify(`场次 ${session.examNo} 已发布`)
  } catch (error) {
    edu.failToast(error)
  }
}

function openScore(row) {
  scoreDialog.item = row
  scoreDialog.error = ''
  Object.assign(scoreForm, {
    examScore: row.examScore || 0,
    interviewScore: row.interviewScore || 0,
    remark: ''
  })
  scoreDialog.open = true
}

async function submitScore() {
  scoreDialog.busy = true
  scoreDialog.error = ''
  try {
    const updated = await edu.api.recordApplicationExamResult(scoreDialog.item.applicationId, {
      examId: scoreDialog.item.examId || '',
      examScore: Number(scoreForm.examScore),
      interviewScore: Number(scoreForm.interviewScore),
      remark: scoreForm.remark
    })
    edu.notify(`成绩已保存：总分 ${updated.totalScore}${updated.qualified ? '，已入围' : '，未达线'}`)
    scoreDialog.open = false
    await load()
  } catch (error) {
    scoreDialog.error = edu.describeError(error)
  } finally {
    scoreDialog.busy = false
  }
}

function planLabel(planId) {
  const plan = state.plans.find(item => item.planId === planId)
  return plan ? `${plan.majorName} · ${plan.batchCode}` : planId
}

onMounted(load)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="已排考试" :value="stats.scheduled" hint="报名状态为已排考试" tone="brass" />
      <StatTile label="已录成绩" :value="stats.scored" hint="至少一项成绩非空" />
      <StatTile label="入围考生" :value="stats.qualified" hint="总分达到计划分数线" />
      <StatTile label="本次新建场次" :value="stats.sessions" hint="发布后可打印准考证" tone="accent" />
    </div>

    <div v-if="state.error" class="edu-note is-danger">
      <div>考试数据加载失败：{{ state.error }}</div>
    </div>

    <div class="edu-toolbar">
      <div class="edu-hint" style="flex: 1;">
        成绩录入后按计划最低分数线判定入围；未录成绩不阻止录取，但录取看板会提示。
      </div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">刷新</button>
      <button v-if="canWrite" class="edu-btn is-primary" type="button" @click="openCreate">新建考试场次</button>
    </div>

    <div class="edu-grid-main">
      <section class="edu-card">
        <div class="edu-card-head">
          <div>
            <h2>考生成绩</h2>
            <p>审核通过及已排考试的考生，可按场次录入笔试与面试成绩</p>
          </div>
          <span class="edu-tag">{{ candidates.length }} 人</span>
        </div>
        <div class="edu-card-body is-flush">
          <DataTable
            :columns="columns"
            :rows="candidates"
            row-key="applicationId"
            :loading="state.loading"
            empty-text="暂无待考试考生"
            empty-hint="报名审核通过后自动进入考试名单。"
          >
            <template #cell-applicantName="{ row }">
              <div><strong>{{ row.applicantName }}</strong></div>
              <div class="edu-hint">{{ planLabel(row.planId) }}</div>
            </template>
            <template #cell-firstChoiceMajor="{ row }">
              {{ edu.meta.majors.find(item => item.value === row.firstChoiceMajor)?.label || row.firstChoiceMajor }}
            </template>
            <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
            <template #cell-examScore="{ row }">{{ row.examScore ?? '—' }}</template>
            <template #cell-interviewScore="{ row }">{{ row.interviewScore ?? '—' }}</template>
            <template #cell-totalScore="{ row }">{{ row.totalScore ?? '—' }}</template>
            <template #cell-qualified="{ row }">
              <span :class="row.qualified ? 'edu-ok-text' : 'edu-muted'">{{ row.qualified ? '入围' : '—' }}</span>
            </template>
            <template #cell-actions="{ row }">
              <button
                v-if="applicationActionState(row, edu.can).examResult.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openScore(row)"
              >录成绩</button>
              <span v-else class="edu-hint">{{ applicationActionState(row, edu.can).examResult.reason }}</span>
            </template>
          </DataTable>
        </div>
      </section>

      <aside class="edu-stack">
        <section class="edu-card">
          <div class="edu-card-head">
            <div><h3>本次新建场次</h3><p>场次创建后可发布</p></div>
          </div>
          <div class="edu-card-body">
            <div v-if="!state.sessions.length" class="edu-empty" style="padding: 10px 0;">
              <span class="edu-empty-mark">空</span>
              <div><strong>尚未新建场次</strong><p>点击「新建考试场次」安排笔试或面试。</p></div>
            </div>
            <div v-for="session in state.sessions" :key="session.examId" class="edu-card" style="margin-bottom: 10px;">
              <div class="edu-card-body" style="padding: 11px 12px;">
                <div class="edu-split">
                  <strong>{{ optionLabel(ADMISSION_EXAM_TYPES, session.examType) }} · {{ session.examNo }}</strong>
                  <StatusPill :status="session.status" />
                </div>
                <div class="edu-hint" style="margin-top: 5px;">
                  {{ session.examDate }} {{ session.startTime }}-{{ session.endTime }} · {{ session.venueText }} · 容量 {{ session.capacity }}
                </div>
                <div class="edu-actions" style="margin-top: 8px;">
                  <button
                    v-if="session.status === 'PLANNED'"
                    class="edu-btn is-ghost is-small"
                    type="button"
                    @click="publishSession(session)"
                  >发布场次</button>
                  <span v-else class="edu-tag is-pine">已发布</span>
                </div>
              </div>
            </div>
          </div>
        </section>

        <section class="edu-card">
          <div class="edu-card-head"><div><h3>考场容量提示</h3><p>与 EAM 教室只读联动</p></div></div>
          <div class="edu-card-body">
            <div class="edu-note">
              <div>
                考场引用的教室来自 EAM 设施空间，仅保存 roomId 与容量快照；
                EAM 不可用时可填写文字考场，页面标注「教室未校验」。
              </div>
            </div>
          </div>
        </section>
      </aside>
    </div>

    <ModalDialog
      :open="createDialog.open"
      title="新建入学考试场次"
      subtitle="按计划与校区安排笔试、面试或实操，指定监考教师。"
      width="720px"
      :busy="createDialog.busy"
      confirm-text="创建场次"
      @close="createDialog.open = false"
      @confirm="submitCreate"
    >
      <div v-if="createDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ createDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>招生计划 <span class="edu-required">*</span></label>
          <select v-model="form.planId" class="edu-select" @change="changePlan">
            <option v-for="plan in state.plans.filter(item => item.status === 'PUBLISHED')" :key="plan.planId" :value="plan.planId">
              {{ plan.majorName }} · {{ plan.batchCode }}
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>校区 <span class="edu-required">*</span></label>
          <select v-model="form.campusId" class="edu-select">
            <option v-for="item in edu.meta.campuses" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>考试类型</label>
          <select v-model="form.examType" class="edu-select">
            <option v-for="item in ADMISSION_EXAM_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>考试日期 <span class="edu-required">*</span></label>
          <input v-model="form.examDate" class="edu-input" type="date" />
        </div>
        <div class="edu-field">
          <label>开始时间</label>
          <input v-model="form.startTime" class="edu-input" type="time" />
        </div>
        <div class="edu-field">
          <label>结束时间</label>
          <input v-model="form.endTime" class="edu-input" type="time" />
        </div>
        <div class="edu-field">
          <label>教室（EAM）</label>
          <select v-model="form.venueRoomId" class="edu-select" @change="changeRoom">
            <option value="">文字填写 / 待定</option>
            <option v-for="item in edu.meta.rooms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>考场文字 <span class="edu-required">*</span></label>
          <input v-model="form.venueText" class="edu-input" placeholder="如：云麓 A101" />
        </div>
        <div class="edu-field">
          <label>容量</label>
          <input v-model.number="form.capacity" class="edu-input" type="number" min="1" />
        </div>
        <div class="edu-field is-span-2">
          <label>监考教师</label>
          <div class="edu-inline" style="gap: 10px;">
            <label v-for="teacher in edu.meta.teachers" :key="teacher.value" class="edu-check">
              <input
                type="checkbox"
                :checked="form.invigilatorIds.includes(teacher.value)"
                @change="toggleInvigilator(teacher.value)"
              />
              {{ teacher.label }}
            </label>
          </div>
          <span class="edu-hint">至少选择一名监考；教师手机号不返回，通知走工作台消息。</span>
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="scoreDialog.open"
      title="录入考试成绩"
      :subtitle="scoreDialog.item ? `${scoreDialog.item.applicantName} · ${scoreDialog.item.applicationNo}` : ''"
      width="520px"
      :busy="scoreDialog.busy"
      confirm-text="保存成绩"
      @close="scoreDialog.open = false"
      @confirm="submitScore"
    >
      <div v-if="scoreDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ scoreDialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>笔试成绩</label>
          <input v-model.number="scoreForm.examScore" class="edu-input" type="number" min="0" max="1000" />
        </div>
        <div class="edu-field">
          <label>面试成绩</label>
          <input v-model.number="scoreForm.interviewScore" class="edu-input" type="number" min="0" max="1000" />
        </div>
        <div class="edu-field is-span-2">
          <label>备注</label>
          <input v-model="scoreForm.remark" class="edu-input" maxlength="200" />
        </div>
      </div>
    </ModalDialog>
  </div>
</template>
