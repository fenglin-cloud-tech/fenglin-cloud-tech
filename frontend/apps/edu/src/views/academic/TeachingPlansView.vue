<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu } from '../../composables'
import { EDU_PERMISSIONS, WEEK_PATTERNS, optionLabel } from '../../constants'
import { teachingPlanActionState } from '../../permissions'

const edu = useEdu()
const canWrite = computed(() => edu.can(EDU_PERMISSIONS.ACADEMIC_WRITE))

const filters = reactive({ majorCode: '', grade: '', status: '' })
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '', courses: []
})
const dialog = reactive({ open: false, busy: false, error: '' })
const form = reactive({})

const columns = [
  { key: 'planNo', label: '计划号', width: '136px' },
  { key: 'courseName', label: '课程' },
  { key: 'majorCode', label: '专业 / 年级', width: '150px' },
  { key: 'teacherName', label: '任课教师', width: '96px' },
  { key: 'weeklyHours', label: '周学时', width: '70px', align: 'right', mono: true },
  { key: 'totalHours', label: '总课时', width: '70px', align: 'right', mono: true },
  { key: 'startWeek', label: '周次', width: '90px' },
  { key: 'status', label: '状态', width: '82px' },
  { key: 'actions', label: '操作', width: '100px' }
]

const stats = computed(() => ({
  total: state.total,
  active: state.items.filter(item => item.status === 'ACTIVE').length,
  pending: state.items.filter(item => ['DRAFT', 'PENDING'].includes(item.status)).length,
  hours: state.items.reduce((sum, item) => sum + (item.totalHours || 0), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const page = await edu.api.teachingPlans({
      term: edu.filters.term,
      majorCode: filters.majorCode,
      grade: filters.grade,
      status: filters.status,
      page: state.page,
      size: state.size
    })
    Object.assign(state, page)
    edu.absorb({ teachingPlans: page.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

async function loadCourses() {
  try {
    const page = await edu.api.courses({ size: 100 })
    state.courses = page.items.filter(item => item.isActive)
    edu.absorb({ courses: page.items })
  } catch {
    state.courses = []
  }
}

function resetForm() {
  Object.assign(form, {
    term: edu.filters.term,
    courseId: '',
    departmentId: edu.meta.departments[0]?.value || '',
    majorCode: edu.meta.majors[0]?.value || '',
    grade: edu.meta.grades[0]?.value || '',
    credits: 3,
    totalHours: 48,
    weeklyHours: 4,
    startWeek: 1,
    endWeek: 16,
    weekPattern: 'ALL',
    teacherId: edu.meta.teachers[0]?.value || ''
  })
}

function openCreate() {
  resetForm()
  dialog.error = ''
  dialog.open = true
}

function changeCourse() {
  const course = state.courses.find(item => item.courseId === form.courseId)
  if (course) {
    form.credits = course.credits
    form.totalHours = course.totalHours
    form.departmentId = course.departmentId
  }
}

async function submit() {
  const required = ['term', 'courseId', 'departmentId', 'majorCode', 'grade', 'credits', 'totalHours', 'weeklyHours', 'startWeek', 'endWeek', 'weekPattern', 'teacherId']
  const missing = required.filter(key => form[key] === '' || form[key] === undefined)
  if (missing.length) {
    dialog.error = `请填写：${missing.join('、')}`
    return
  }
  if (Number(form.startWeek) > Number(form.endWeek)) {
    dialog.error = '起始周不能晚于结束周'
    return
  }
  dialog.busy = true
  dialog.error = ''
  try {
    const created = await edu.api.createTeachingPlan({
      ...form,
      credits: Number(form.credits),
      totalHours: Number(form.totalHours),
      weeklyHours: Number(form.weeklyHours),
      startWeek: Number(form.startWeek),
      endWeek: Number(form.endWeek)
    })
    edu.notify(`教学计划 ${created.planNo} 已创建（草稿）`)
    dialog.open = false
    await load()
  } catch (error) {
    dialog.error = edu.describeError(error)
  } finally {
    dialog.busy = false
  }
}

async function approve(row, decision) {
  const gate = teachingPlanActionState(row, edu.can).approve
  if (!gate.allowed) {
    edu.notify(gate.reason, 'error')
    return
  }
  try {
    await edu.api.approveTeachingPlan(row.planId, { decision, comment: '' })
    edu.notify(decision === 'APPROVED' ? '教学计划已审核通过' : '教学计划已退回草稿')
    await load()
  } catch (error) {
    edu.failToast(error)
  }
}

function changePage(page) {
  state.page = page
  load()
}

onMounted(async () => {
  await loadCourses()
  await load()
})
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="教学计划" :value="stats.total" hint="当前学期与筛选" />
      <StatTile label="执行中" :value="stats.active" hint="已生成教学班" />
      <StatTile label="待审核" :value="stats.pending" hint="草稿 / 待审核" tone="brass" />
      <StatTile label="课时合计" :value="stats.hours" hint="当前页" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>学期</label>
        <span class="edu-tag is-pine">{{ edu.filters.term }}</span>
      </div>
      <div class="edu-field">
        <label>专业</label>
        <select v-model="filters.majorCode" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部专业</option>
          <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>年级</label>
        <select v-model="filters.grade" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部年级</option>
          <option v-for="item in edu.meta.grades" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="edu-field">
        <label>状态</label>
        <select v-model="filters.status" class="edu-select" @change="state.page = 1; load()">
          <option value="">全部状态</option>
          <option value="DRAFT">草稿</option>
          <option value="PENDING">待审核</option>
          <option value="APPROVED">已通过</option>
          <option value="ACTIVE">执行中</option>
          <option value="CLOSED">已关闭</option>
        </select>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">查询</button>
      <button v-if="canWrite" class="edu-btn is-primary" type="button" @click="openCreate">编制计划</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>教学计划</h2><p>审核通过后方可生成教学班与排课；周学时与起止周决定课表占位</p></div>
        <span class="edu-tag">{{ state.total }} 条</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="planId"
          :loading="state.loading"
          empty-text="当前学期没有教学计划"
          empty-hint="先选择课程并编制计划，审核后进入排课。"
        >
          <template #cell-planNo="{ row }"><span class="edu-num">{{ row.planNo }}</span></template>
          <template #cell-courseName="{ row }">
            <div><strong>{{ row.courseName }}</strong></div>
            <div class="edu-hint">{{ row.credits }} 学分</div>
          </template>
          <template #cell-majorCode="{ row }">
            {{ edu.meta.majors.find(item => item.value === row.majorCode)?.label || row.majorCode || '公共课' }}
            <div class="edu-hint">{{ row.grade }} 级</div>
          </template>
          <template #cell-teacherName="{ row }">{{ row.teacherName || '待定' }}</template>
          <template #cell-startWeek="{ row }">{{ row.startWeek }}-{{ row.endWeek }} 周 · {{ optionLabel(WEEK_PATTERNS, row.weekPattern) }}</template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-actions="{ row }">
            <div class="edu-actions">
              <button
                v-if="canWrite && teachingPlanActionState(row, edu.can).approve.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="approve(row, 'APPROVED')"
              >通过</button>
              <button
                v-if="canWrite && teachingPlanActionState(row, edu.can).approve.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="approve(row, 'REJECTED')"
              >退回</button>
              <span v-else-if="!canWrite" class="edu-hint">只读</span>
              <span v-else class="edu-hint">已审核</span>
            </div>
          </template>
        </DataTable>
        <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
      </div>
    </section>

    <ModalDialog
      :open="dialog.open"
      title="编制教学计划"
      subtitle="课程、专业、年级、学期共同定位一个教学计划。"
      width="720px"
      :busy="dialog.busy"
      confirm-text="保存草稿"
      @close="dialog.open = false"
      @confirm="submit"
    >
      <div v-if="dialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ dialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field">
          <label>学期</label>
          <select v-model="form.term" class="edu-select">
            <option v-for="item in edu.meta.terms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>课程 <span class="edu-required">*</span></label>
          <select v-model="form.courseId" class="edu-select" @change="changeCourse">
            <option value="">请选择课程</option>
            <option v-for="item in state.courses" :key="item.courseId" :value="item.courseId">
              {{ item.courseCode }} · {{ item.name }}
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>开课院系</label>
          <select v-model="form.departmentId" class="edu-select">
            <option v-for="item in edu.meta.departments" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>专业 <span class="edu-required">*</span></label>
          <select v-model="form.majorCode" class="edu-select">
            <option v-for="item in edu.meta.majors" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>年级 <span class="edu-required">*</span></label>
          <select v-model="form.grade" class="edu-select">
            <option v-for="item in edu.meta.grades" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>任课教师</label>
          <select v-model="form.teacherId" class="edu-select">
            <option v-for="item in edu.meta.teachers" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>学分</label>
          <input v-model.number="form.credits" class="edu-input" type="number" min="0.5" step="0.5" />
        </div>
        <div class="edu-field">
          <label>总课时</label>
          <input v-model.number="form.totalHours" class="edu-input" type="number" min="1" />
        </div>
        <div class="edu-field">
          <label>周学时</label>
          <input v-model.number="form.weeklyHours" class="edu-input" type="number" min="1" />
        </div>
        <div class="edu-field">
          <label>周次模式</label>
          <select v-model="form.weekPattern" class="edu-select">
            <option v-for="item in WEEK_PATTERNS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>起始周</label>
          <input v-model.number="form.startWeek" class="edu-input" type="number" min="1" max="30" />
        </div>
        <div class="edu-field">
          <label>结束周</label>
          <input v-model.number="form.endWeek" class="edu-input" type="number" min="1" max="30" />
        </div>
      </div>
    </ModalDialog>
  </div>
</template>
