<script setup>
import { computed, onMounted, reactive } from 'vue'
import DataTable from '../../components/DataTable.vue'
import StatusPill from '../../components/StatusPill.vue'
import StatTile from '../../components/StatTile.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import ModalDialog from '../../components/ModalDialog.vue'
import { useEdu, dateLocal } from '../../composables'
import { dateText } from '../../format'
import { EDU_PERMISSIONS, EXAM_TYPES, optionLabel } from '../../constants'
import { examActionState } from '../../permissions'

const edu = useEdu()
const canExam = computed(() => edu.can(EDU_PERMISSIONS.ACADEMIC_EXAM))

const filters = reactive({ examDate: '' })
const state = reactive({
  items: [], total: 0, page: 1, size: 20, pages: 1, loading: false, error: '', classes: []
})
const dialog = reactive({ open: false, busy: false, error: '' })
const form = reactive({})
const cancelDialog = reactive({ open: false, busy: false, error: '', item: null, reason: '' })

const columns = [
  { key: 'examNo', label: '考试编号', width: '136px' },
  { key: 'courseName', label: '课程 / 教学班' },
  { key: 'examType', label: '类型', width: '72px' },
  { key: 'examDate', label: '日期', width: '100px' },
  { key: 'time', label: '时间', width: '108px' },
  { key: 'roomText', label: '考场', width: '118px' },
  { key: 'studentCount', label: '人数', width: '62px', align: 'right', mono: true },
  { key: 'status', label: '状态', width: '82px' },
  { key: 'actions', label: '操作', width: '118px' }
]

const stats = computed(() => ({
  total: state.total,
  planned: state.items.filter(item => item.status === 'PLANNED').length,
  published: state.items.filter(item => item.status === 'PUBLISHED').length,
  students: state.items.reduce((sum, item) => sum + (item.studentCount || 0), 0)
}))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const [exams, classes] = await Promise.all([
      edu.api.exams({
        term: edu.filters.term,
        examDate: filters.examDate,
        page: state.page,
        size: state.size
      }),
      edu.api.classes({ term: edu.filters.term, classType: 'TEACHING', size: 100 })
    ])
    Object.assign(state, exams)
    state.classes = classes.items
    edu.absorb({ exams: exams.items, classes: classes.items })
  } catch (error) {
    state.error = edu.describeError(error)
  } finally {
    state.loading = false
  }
}

function resetForm() {
  Object.assign(form, {
    term: edu.filters.term,
    classId: '',
    courseId: '',
    examType: 'FINAL',
    examDate: dateLocal(30),
    startTime: '09:00',
    endTime: '11:00',
    roomId: '',
    roomText: '',
    invigilatorIds: [],
    studentCount: 0
  })
}

function openCreate() {
  resetForm()
  dialog.error = ''
  dialog.open = true
}

function changeClass() {
  const klass = state.classes.find(item => item.classId === form.classId)
  if (klass) {
    form.courseId = klass.courseId
    form.studentCount = klass.studentCount
  }
}

function changeRoom() {
  const room = edu.meta.rooms.find(item => item.value === form.roomId)
  if (room) {
    form.roomText = room.label
  }
}

function toggleInvigilator(id) {
  const index = form.invigilatorIds.indexOf(id)
  if (index >= 0) {
    form.invigilatorIds.splice(index, 1)
  } else {
    form.invigilatorIds.push(id)
  }
}

async function submit() {
  const required = ['term', 'classId', 'courseId', 'examType', 'examDate', 'startTime', 'endTime']
  const missing = required.filter(key => !form[key])
  if (missing.length) {
    dialog.error = `请填写：${missing.join('、')}`
    return
  }
  if (!form.invigilatorIds.length) {
    dialog.error = '请至少选择一名监考教师'
    return
  }
  dialog.busy = true
  dialog.error = ''
  try {
    const created = await edu.api.createExam({ ...form, studentCount: Number(form.studentCount) })
    edu.notify(`考试安排 ${created.examNo} 已创建`)
    dialog.open = false
    await load()
  } catch (error) {
    dialog.error = edu.describeError(error)
  } finally {
    dialog.busy = false
  }
}

async function publish(row) {
  const gate = examActionState(row, edu.can).publish
  if (!gate.allowed) {
    edu.notify(gate.reason, 'error')
    return
  }
  try {
    await edu.api.publishExam(row.examId)
    edu.notify('考试安排已发布')
    await load()
  } catch (error) {
    edu.failToast(error)
  }
}

function openCancel(row) {
  cancelDialog.item = row
  cancelDialog.reason = ''
  cancelDialog.error = ''
  cancelDialog.open = true
}

async function submitCancel() {
  if (!cancelDialog.reason) {
    cancelDialog.error = '请填写取消原因'
    return
  }
  cancelDialog.busy = true
  cancelDialog.error = ''
  try {
    await edu.api.cancelExam(cancelDialog.item.examId, cancelDialog.reason)
    edu.notify('考试安排已取消')
    cancelDialog.open = false
    await load()
  } catch (error) {
    cancelDialog.error = edu.describeError(error)
  } finally {
    cancelDialog.busy = false
  }
}

function changePage(page) {
  state.page = page
  load()
}

onMounted(load)
</script>

<template>
  <div class="edu-stack">
    <div class="edu-stats">
      <StatTile label="考试安排" :value="stats.total" hint="当前学期" />
      <StatTile label="待发布" :value="stats.planned" hint="已计划未发布" tone="brass" />
      <StatTile label="已发布" :value="stats.published" hint="学生可查" />
      <StatTile label="参考人次" :value="stats.students" hint="当前页合计" tone="accent" />
    </div>

    <div class="edu-toolbar">
      <div class="edu-field">
        <label>考试日期</label>
        <input v-model="filters.examDate" class="edu-input" type="date" @change="state.page = 1; load()" />
      </div>
      <div class="edu-field">
        <label>学期</label>
        <span class="edu-tag is-pine">{{ edu.filters.term }}</span>
      </div>
      <div class="edu-toolbar-spacer"></div>
      <button class="edu-btn is-ghost" type="button" :disabled="state.loading" @click="load">刷新</button>
      <button v-if="canExam" class="edu-btn is-primary" type="button" @click="openCreate">安排考试</button>
    </div>

    <div v-if="state.error" class="edu-note is-danger">{{ state.error }}</div>

    <section class="edu-card">
      <div class="edu-card-head">
        <div><h2>考试安排</h2><p>同一教学班同一时段只能有一场考试；发布后进入只读，取消需留痕</p></div>
        <span class="edu-tag">{{ state.total }} 场</span>
      </div>
      <div class="edu-card-body is-flush">
        <DataTable
          :columns="columns"
          :rows="state.items"
          row-key="examId"
          :loading="state.loading"
          empty-text="当前学期没有考试安排"
          empty-hint="为教学班安排期末、期中或补考。"
        >
          <template #cell-examNo="{ row }"><span class="edu-num">{{ row.examNo }}</span></template>
          <template #cell-courseName="{ row }">
            <div><strong>{{ row.courseName }}</strong></div>
            <div class="edu-hint">{{ row.className }}</div>
          </template>
          <template #cell-examType="{ row }">{{ optionLabel(EXAM_TYPES, row.examType) }}</template>
          <template #cell-examDate="{ row }">{{ dateText(row.examDate) }}</template>
          <template #cell-time="{ row }">{{ row.startTime }}-{{ row.endTime }}</template>
          <template #cell-roomText="{ row }">{{ row.roomText || '待定' }}</template>
          <template #cell-status="{ row }"><StatusPill :status="row.status" /></template>
          <template #cell-actions="{ row }">
            <div class="edu-actions">
              <button
                v-if="examActionState(row, edu.can).publish.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="publish(row)"
              >发布</button>
              <button
                v-if="examActionState(row, edu.can).cancel.allowed"
                class="edu-btn is-text is-small"
                type="button"
                @click="openCancel(row)"
              >取消</button>
              <span v-if="!examActionState(row, edu.can).publish.visible" class="edu-hint">只读</span>
            </div>
          </template>
        </DataTable>
        <PaginationBar :page="state.page" :size="state.size" :total="state.total" :pages="state.pages" @change="changePage" />
      </div>
    </section>

    <ModalDialog
      :open="dialog.open"
      title="安排考试"
      subtitle="考试时间与考场需避开同班级其他考试；监考教师至少一人。"
      width="720px"
      :busy="dialog.busy"
      confirm-text="创建考试"
      @close="dialog.open = false"
      @confirm="submit"
    >
      <div v-if="dialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ dialog.error }}</div>
      <div class="edu-form-grid">
        <div class="edu-field is-span-2">
          <label>教学班 <span class="edu-required">*</span></label>
          <select v-model="form.classId" class="edu-select" @change="changeClass">
            <option value="">请选择教学班</option>
            <option v-for="item in state.classes" :key="item.classId" :value="item.classId">
              {{ item.className }} · {{ item.studentCount }} 人
            </option>
          </select>
        </div>
        <div class="edu-field">
          <label>考试类型</label>
          <select v-model="form.examType" class="edu-select">
            <option v-for="item in EXAM_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>考试日期</label>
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
          <label>考场（EAM）</label>
          <select v-model="form.roomId" class="edu-select" @change="changeRoom">
            <option value="">待定 / 文字填写</option>
            <option v-for="item in edu.meta.rooms" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="edu-field">
          <label>考场文字</label>
          <input v-model="form.roomText" class="edu-input" />
        </div>
        <div class="edu-field">
          <label>参考人数</label>
          <input v-model.number="form.studentCount" class="edu-input" type="number" min="0" />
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
        </div>
      </div>
    </ModalDialog>

    <ModalDialog
      :open="cancelDialog.open"
      title="取消考试"
      :subtitle="cancelDialog.item?.examNo || ''"
      width="480px"
      :busy="cancelDialog.busy"
      confirm-text="确认取消"
      @close="cancelDialog.open = false"
      @confirm="submitCancel"
    >
      <div v-if="cancelDialog.error" class="edu-note is-danger" style="margin-bottom: 12px;">{{ cancelDialog.error }}</div>
      <div class="edu-field">
        <label>取消原因 <span class="edu-required">*</span></label>
        <textarea v-model="cancelDialog.reason" class="edu-textarea" maxlength="200"></textarea>
      </div>
    </ModalDialog>
  </div>
</template>
